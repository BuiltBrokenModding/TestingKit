"""Script sections and video highlights for any harness object.

The helpers accept whatever offers the harness calls they use, so these wrappers do nothing when the harness has no
annotation methods. `HarnessClient` has them; they only change the console, the action log and the replay video.
"""

from contextlib import nullcontext


def _annotation(harness, name, *arguments):
	# Looked up on the class, so that objects which make up attributes, such as mocks, are left alone
	if getattr(type(harness), name, None) is None:
		return nullcontext()
	return getattr(harness, name)(*arguments)


def section(harness, title):
	"""Names the part of a script run inside the block."""
	return _annotation(harness, "section", title)


def highlight_slots(harness, indexes, label=None):
	"""Boxes container slots in the replay video while the block runs."""
	return _annotation(harness, "highlight_slots", indexes, label)
