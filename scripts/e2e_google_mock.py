"""Dedicated browser-test server. No credentials or external traffic are required."""

import json
import tempfile
from pathlib import Path
from unittest.mock import patch

import uvicorn
from docintel.adapters import gemini
from docintel.api.app import create_app
from docintel.config import Settings


def mock_generate(settings, png):
    assert settings.gemini_model in {"gemini-browser-mock", "gemini-browser-alternate"}
    assert png.startswith(b"\x89PNG")
    data = dict.fromkeys(gemini.HEAD)
    data.update(
        invoice_number="00004",
        invoice_date="2026-12-12",
        seller_name="Cửa hàng Mẫu",
        total_amount="45000",
        currency="VND",
        subtotal="45000",
        items=[
            {
                "product_code": "R01",
                "product_name": "Táo đỏ",
                "unit": "kg",
                "quantity": "1,5",
                "unit_price": "30000",
                "discount_amount": "0",
                "line_amount": "45000",
            }
        ],
    )
    return {
        "candidates": [
            {"finishReason": "STOP", "content": {"parts": [{"text": json.dumps(data)}]}}
        ]
    }


if __name__ == "__main__":
    with (
        tempfile.TemporaryDirectory() as folder,
        patch.object(gemini, "generate", mock_generate),
    ):
        config = Settings(
            _env_file=None,
            gemini_enabled=True,
            gemini_model="gemini-browser-mock",
            gemini_models=["gemini-browser-mock", "gemini-browser-alternate"],
            gemini_api_key="mock-only",
            runtime_dir=Path(folder),
            provider_mode="unconfigured",
            cors_origins=["http://127.0.0.1:15173"],
        )
        uvicorn.run(
            create_app(config), host="127.0.0.1", port=18811, log_level="warning"
        )
