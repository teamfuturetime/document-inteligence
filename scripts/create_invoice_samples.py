"""Render three new synthetic development cases. Never import this from inference."""

import argparse
import hashlib
import json
from pathlib import Path

from docintel.domain.documents import DetailedInvoice
from docintel.domain.invoice import HEAD
from PIL import Image, ImageDraw, ImageFont


def render(root: Path, font: str):
    hashes = {}
    for number, rows, discount, tax in [
        ("04", [("R01", "Táo đỏ", "kg", "1.5", 30000, 0)], 0, None),
        ("09", [("B03", "Bánh quy", "hộp", "2", 50000, 0)], 10000, 9000),
        (
            "10",
            [
                ("A01", "Sữa tươi", "hộp", "2", 20000, 1000),
                ("A01", "Sữa tươi", "hộp", "1", 20000, 2000),
            ],
            0,
            None,
        ),
    ]:
        sample = "HD" + number
        data = dict.fromkeys(HEAD)
        data.update(
            invoice_number="000" + number,
            invoice_date="2026-12-12",
            seller_name="Cửa hàng Mẫu",
            currency="VND",
            items=[],
            discount_amount=discount,
            service_fee=0,
            tax_amount=tax,
        )
        image = Image.new("RGB", (1300, 900), "white")
        draw = ImageDraw.Draw(image)

        def line(x, y, label, size=32, draw=draw):
            draw.text(
                (x, y), str(label), font=ImageFont.truetype(font, size), fill="black"
            )

        def money(v):
            return f"{v:,}".replace(",", ".")

        line(52, 32, "HÓA ĐƠN BÁN HÀNG  ·  MẪU GIẢ LẬP", 48)
        line(52, 120, "Đơn vị bán hàng: " + data["seller_name"])
        line(52, 178, "Số hóa đơn: " + data["invoice_number"])
        line(680, 178, "Ngày: 12/12/2026")

        def columns(y, values):
            for x, label in zip(
                (52, 197, 480, 605, 715, 890, 1070), values, strict=True
            ):
                line(x, y, label, 28)

        columns(
            268,
            ["Mã hàng", "Tên hàng", "ĐVT", "SL", "Đơn giá", "Giảm giá", "Thành tiền"],
        )
        draw.line((50, 322, 1250, 322), fill="black", width=2)
        for n, (code, name, unit, qty, price, off) in enumerate(rows, 1):
            amount = int(float(qty) * price) - off
            columns(
                280 + n * 65,
                [
                    code,
                    name,
                    unit,
                    qty.replace(".", ","),
                    money(price),
                    money(off),
                    money(amount),
                ],
            )
            data["items"].append(
                {
                    "line_no": n,
                    "product_code": code,
                    "product_name": name,
                    "unit": unit,
                    "quantity": qty,
                    "unit_price": price,
                    "discount_amount": off,
                    "line_amount": amount,
                }
            )
        draw.line((50, 488, 1250, 488), fill="black", width=2)
        subtotal = sum(row["line_amount"] for row in data["items"])
        total = subtotal - discount + (tax if tax is not None else 0)
        data.update(subtotal=subtotal, total_amount=total)
        line(640, 510, "Tổng tiền hàng: " + money(subtotal))
        line(640, 568, "Giảm giá toàn đơn: " + money(discount))
        if tax is not None:
            data.update(tax_rate="10", tax_included="no")
            line(640, 626, "Thuế cộng ngoài 10%: " + money(tax))
        line(640, 684, "Phí dịch vụ: 0")
        line(52, 790, "TỔNG THANH TOÁN: " + money(total) + " VND", 43)
        png = root / "images" / (sample + ".png")
        target = root / "expected" / (sample + ".json")
        for path in (png, target):
            path.parent.mkdir(exist_ok=True, parents=True)
            if path.exists():
                raise FileExistsError(path)
        image.save(png)
        record = {
            "sample_id": sample,
            "data_origin": "synthetic",
            "data": DetailedInvoice.model_validate(data).model_dump(),
        }
        target.write_text(
            json.dumps(record, ensure_ascii=False, indent=2) + "\n", encoding="utf8"
        )
        for path in (png, target):
            hashes[path.relative_to(root).as_posix()] = hashlib.sha256(
                path.read_bytes()
            ).hexdigest()
    (root / "manifest.json").write_text(
        json.dumps({"version": "synthetic-v1", "sha256": hashes}, indent=2) + "\n",
        encoding="utf8",
    )


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--font", required=True)
    args = parser.parse_args()
    render(Path("data/gemini-invoices"), args.font)
