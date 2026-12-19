import pytest

from docintel.config import Settings


def test_private_file(tmp_path):
    file = tmp_path / ".env.gemini"
    file.write_text(
        "DOCINTEL_GEMINI_API_KEY=sentinel-not-real\n"
        'DOCINTEL_GEMINI_MODELS=["gemini-test"]\n'
        "DOCINTEL_GEMINI_MODEL=gemini-test\nDOCINTEL_GEMINI_ENABLED=true\n"
    )
    settings = Settings(_env_file=file)
    assert settings.gemini_error is None
    assert "sentinel-not-real" not in repr(settings) + settings.model_dump_json()
    settings.provider_mode = "fixture"
    assert settings.gemini_error == "GEMINI_DISABLED"


@pytest.mark.parametrize(
    "models", [[], ["gemini-other"], ["gemini-test"] * 2, ["gemini-test", "../"]]
)
def test_allowlist(models):
    settings = Settings(
        _env_file=None, gemini_enabled=True, gemini_model="gemini-test", gemini_models=models
    )
    assert settings.gemini_error == "GEMINI_INVALID_MODEL"
    settings.gemini_models = ["gemini-test"]
    assert settings.gemini_error == "GEMINI_MISSING_KEY"
