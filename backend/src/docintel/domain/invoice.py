"""Version 2 invoice cells. Only raw text crosses the model boundary."""

from decimal import Decimal, localcontext
from typing import Annotated, Literal
from uuid import uuid4

from document_pipeline.normalization import normalize, text_value
from pydantic import Field, model_validator

from docintel.domain.models import Confidence, Contract

Money = Annotated[int, Field(ge=0, le=9007199254740991)]
DecimalText = Annotated[str, Field(pattern=r"^[0-9]{1,16}(\.[0-9]{1,8})?$")]
RowId = Annotated[str, Field(pattern="^[a-f0-9]{32}$")]
Raw = Annotated[str, Field(max_length=2048)]
MONEY = {
    "unit_price",
    "discount_amount",
    "line_amount",
    "subtotal",
    "tax_amount",
    "service_fee",
    "cash_received",
    "change_amount",
    "total_amount",
}


class Item(Contract):
    line_no: int = Field(ge=1)
    product_code: str | None
    product_name: str | None
    unit: str | None
    quantity: DecimalText | None
    unit_price: Money | None
    discount_amount: Money | None
    line_amount: Money | None


class InvoiceDetails(Contract):
    invoice_time: Annotated[str, Field(pattern=r"^([01]\d|2[0-3]):[0-5]\d$")] | None
    seller_address: str | None
    seller_tax_id: str | None
    seller_phone: str | None
    buyer_name: str | None
    buyer_address: str | None
    buyer_tax_id: str | None
    subtotal: Money | None
    discount_amount: Money | None
    tax_rate: DecimalText | None
    tax_amount: Money | None
    tax_included: Literal["yes", "no"] | None
    service_fee: Money | None
    payment_method: str | None
    cash_received: Money | None
    change_amount: Money | None
    items: list[Item]


HEAD = tuple(k for k in InvoiceDetails.model_fields if k != "items")
COLUMNS = tuple(k for k in Item.model_fields if k != "line_no")


def normalized(key: str, raw: str | None):
    if raw is None or not raw.strip():
        return None
    value = text_value(raw)
    if key in MONEY:
        return normalize("total_amount", value)
    if key in {"quantity", "tax_rate"}:
        if key == "tax_rate":
            value = value.removesuffix("%").strip()
        return value.replace(",", ".")
    return normalize(key, value)


class Cell(Contract):
    raw_value: Raw | None
    normalized_value: str | int | None
    observation: Literal["found", "unknown", "not_found"]
    evidence_span_ids: list[str] = Field(default_factory=list)
    confidence: Confidence = Field(default_factory=Confidence)


def cell(key, raw):
    value = normalized(key, raw)
    return Cell(
        raw_value=raw,
        normalized_value=value,
        observation="found" if value is not None else "unknown",
    )


class MachineRow(Contract):
    row_id: RowId = Field(default_factory=lambda: uuid4().hex)
    cells: dict[str, Cell]


class InvoiceMachine(Contract):
    header: dict[str, Cell]
    rows: list[MachineRow] = Field(max_length=200)


class Edit(Contract):
    is_reviewed: Literal[True]
    reviewed_value: Raw | None


class EditedRow(Contract):
    row_id: RowId
    cells: dict[str, Edit]

    @model_validator(mode="after")
    def valid_columns(self):
        if self.cells.keys() - set(COLUMNS):
            raise ValueError("Unknown item column")
        return self


class InvoiceEdits(Contract):
    header: dict[str, Edit]
    rows: list[EditedRow] = Field(max_length=200)

    @model_validator(mode="after")
    def valid_rows(self):
        if self.header.keys() - set(HEAD) or len({r.row_id for r in self.rows}) != len(self.rows):
            raise ValueError("Unknown field or duplicate row")
        return self

    @classmethod
    def initial(cls, machine: InvoiceMachine):
        return cls(header={}, rows=[EditedRow(row_id=r.row_id, cells={}) for r in machine.rows])

    def resolve(self, machine: InvoiceMachine):
        def merge(keys, source, edits):
            return {
                k: normalized(k, edits[k].reviewed_value)
                if k in edits
                else source[k].normalized_value
                if k in source
                else None
                for k in keys
            }

        by_id = {r.row_id: r.cells for r in machine.rows}
        items = [
            dict(line_no=i, **merge(COLUMNS, by_id.get(row.row_id, {}), row.cells))
            for i, row in enumerate(self.rows, 1)
        ]
        return dict(items=items, **merge(HEAD, machine.header, self.header))


def check_totals(data: InvoiceDetails, total: int | None) -> list[str]:
    warnings = []
    missing = False
    with localcontext() as ctx:
        ctx.prec = 48
        for row in data.items:
            if None in (row.quantity, row.unit_price, row.discount_amount, row.line_amount):
                missing = True
            elif Decimal(row.quantity) * row.unit_price - row.discount_amount != row.line_amount:
                warnings.append(f"Dòng {row.line_no} sai thành tiền.")
    if not data.items or data.subtotal is None or any(r.line_amount is None for r in data.items):
        missing = True
    elif sum(r.line_amount for r in data.items) != data.subtotal:
        warnings.append("Tổng tiền hàng không khớp các dòng.")
    tax = (
        0 if data.tax_included == "yes" else data.tax_amount if data.tax_included == "no" else None
    )
    if None in (data.subtotal, data.discount_amount, tax, data.service_fee, total):
        missing = True
    elif data.subtotal - data.discount_amount + tax + data.service_fee != total:
        warnings.append("Tổng thanh toán không khớp.")
    if missing:
        warnings.append("Chưa đủ dữ liệu để kiểm tra toàn bộ phép tính.")
    return warnings
