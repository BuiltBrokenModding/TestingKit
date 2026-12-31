import unittest
from contextlib import contextmanager
from unittest.mock import Mock

from harness_sections import highlight_slots, section


class AnnotatingHarness:
    def __init__(self):
        self.events = []

    @contextmanager
    def section(self, title):
        self.events.append(("start", title))
        yield
        self.events.append(("end", title))

    @contextmanager
    def highlight_slots(self, indexes, label=None):
        self.events.append(("highlight", tuple(indexes), label))
        yield


class HarnessSectionsTest(unittest.TestCase):
    def test_uses_the_annotation_methods_of_the_harness(self):
        harness = AnnotatingHarness()

        with section(harness, "Setup"), highlight_slots(harness, (1, 2), "Watched"):
            pass

        self.assertEqual([("start", "Setup"), ("highlight", (1, 2), "Watched"), ("end", "Setup")], harness.events)

    def test_does_nothing_for_a_harness_without_annotation_support(self):
        harness = Mock()
        ran = []

        with section(harness, "Setup"), highlight_slots(harness, (1,)):
            ran.append(True)

        self.assertEqual([True], ran)
        self.assertEqual([], harness.mock_calls)


if __name__ == "__main__":
    unittest.main()
