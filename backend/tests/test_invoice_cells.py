import pytest
from pydantic import ValidationError

from docintel.domain.invoice import (
    COLUMNS,
    HEAD,
    InvoiceDetails,
    InvoiceEdits,
    InvoiceMachine,
    MachineRow,
    cell,
    check_totals,
)


def test_repeated_codes_decimal_and_explicit_deletion():
    machine = InvoiceMachine(
        header={k: cell(k, None) for k in HEAD},
        rows=[
            MachineRow(
                cells={
                    k: cell(
                        k,
                        {
                            "quantity": "1,5",
                            "unit_price": "10.000",
                            "discount_amount": discount,
                            "line_amount": amount,
                            "product_code": "001",
                        }.get(k),
                    )
                    for k in COLUMNS
                }
            )
            for discount, amount in [("0", "15000"), ("500", "14500")]
        ],
    )
    edits = InvoiceEdits.initial(machine)
    edits.rows.reverse()
    values = edits.resolve(machine)
    assert values["items"][0]["line_amount"] == 14500
    assert values["items"][1]["quantity"] == "1.5"
    values.update(
        subtotal=29500, discount_amount=500, tax_amount=2900, tax_included="no", service_fee=0
    )
    details = InvoiceDetails.model_validate(values)
    assert check_totals(details, 31900) == []
    details.tax_included = "yes"
    assert check_totals(details, 29000) == []
    assert check_totals(details, 31900)
    details.service_fee = None
    assert "Chưa đủ" in check_totals(details, 29000)[0]
    payload = edits.model_dump()
    payload["rows"][0]["cells"]["product_code"] = {"is_reviewed": True, "reviewed_value": None}
    assert InvoiceEdits.model_validate(payload).resolve(machine)["items"][0]["product_code"] is None
    assert machine.rows[1].cells["product_code"].raw_value == "001"
    payload["rows"] *= 2
    with pytest.raises(ValidationError):
        InvoiceEdits.model_validate(payload)
