import numpy as np
import pytest

from core.split import split


def windows():
    sessions = [f"{p}-s{k}" for p in ("P1", "P2", "P3") for k in range(7)]
    session = np.repeat(sessions, 5)
    person = np.array([s.split("-")[0] for s in session])
    return session, person


def test_leave_one_person_out_by_session():
    session, person = windows()
    out = split(session, person, "P2")
    assert set(out[person == "P2"]) == {"test"}
    assert "test" not in set(out[person != "P2"])
    for s in np.unique(session):
        assert len(set(out[session == s])) == 1
    assert len(np.unique(session[out == "val"])) == round(0.15 * 14)


def test_deterministic_and_seeded():
    session, person = windows()
    assert np.array_equal(split(session, person, "P1"), split(session, person, "P1"))
    picks = {tuple(np.unique(session[split(session, person, "P1", seed=s) == "val"])) for s in range(5)}
    assert len(picks) > 1


def test_rejects_unknown_person_and_shared_sessions():
    session, person = windows()
    with pytest.raises(ValueError, match="P9"):
        split(session, person, "P9")
    person[0] = "P2"
    with pytest.raises(ValueError, match="more than one person"):
        split(session, person, "P1")
