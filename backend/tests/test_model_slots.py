import pytest

from backend.app.ai_manager.model_slots import ModelSlotRegistry, ModelSlotUpdate


def test_registry_starts_with_exactly_fifty_slots(tmp_path):
    registry = ModelSlotRegistry(tmp_path / "slots.json")
    slots = registry.list_slots()
    assert len(slots) == 50
    assert slots[0]["slot_id"] == "model-01"
    assert slots[-1]["slot_id"] == "model-50"
    assert all(not slot["enabled"] for slot in slots)


def test_slot_configuration_persists_without_storing_secret(tmp_path, monkeypatch):
    path = tmp_path / "slots.json"
    monkeypatch.setenv("PROVIDER_ONE_KEY", "test-secret-value")
    registry = ModelSlotRegistry(path)
    updated = registry.update_slot("model-01", ModelSlotUpdate(
        display_name="Provider One",
        provider="provider-one",
        adapter="openai_compatible",
        model_id="example-model",
        base_url="https://api.example.com/v1",
        api_key_env="PROVIDER_ONE_KEY",
        enabled=True,
    ).model_dump(exclude_unset=True))

    assert updated["enabled"] is True
    assert registry.get_configured_slots()[0]["api_key_configured"] is True
    assert "test-secret-value" not in path.read_text(encoding="utf-8")
    reloaded = ModelSlotRegistry(path)
    assert reloaded.list_slots()[0]["provider"] == "provider-one"


def test_provider_name_must_be_unique_per_slot(tmp_path):
    registry = ModelSlotRegistry(tmp_path / "slots.json")
    registry.update_slot("model-01", {"provider": "dedicated-provider"})
    with pytest.raises(ValueError, match="unique provider"):
        registry.update_slot("model-02", {"provider": "dedicated-provider"})


def test_enabled_slot_requires_complete_configuration(tmp_path):
    registry = ModelSlotRegistry(tmp_path / "slots.json")
    with pytest.raises(ValueError, match="Cannot enable slot"):
        registry.update_slot("model-01", {"enabled": True})


def test_raw_api_key_is_not_an_accepted_configuration_field():
    with pytest.raises(ValueError):
        ModelSlotUpdate.model_validate({"api_key": "must-not-be-accepted"})


def test_environment_variable_name_is_validated():
    with pytest.raises(ValueError):
        ModelSlotUpdate.model_validate({"api_key_env": "not a valid name"})
