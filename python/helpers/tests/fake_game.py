"""A stand-in for the harness-driven 1.14.4 client, so the reusable steps can be tested without starting Minecraft.

`FakeGame` offers the `HarnessClient` calls the steps use (`getScreen`, mouse, keyboard, `typeText`, screenshots) and
moves between the same screens, with the same layout rules, that the live checks rely on: a main menu with text buttons
in reading order, a world list with a search box, the create-world screen, in-world chat, the pause menu and the
creative inventory. Positions are GUI-scaled pixels on a 427x240 screen.
"""

from types import SimpleNamespace

from harness_client import ACTION_WAIT_MILLIS
from testkit_harness import constants
from testkit_harness.ttypes import (HarnessError, InputResult, MouseButtonResult, MousePosition, OperationPayload,
		OperationResult, OperationState, SequenceResult, SequenceStepResult, StepOutcome, StepPayload, WindowFocusState)

KEY_BACKSPACE = 259
KEY_ENTER = 257
KEY_ESCAPE = 256
KEY_E = 69
KEY_T = 84

WIDTH, HEIGHT = 427, 240
BUTTON = "net.minecraft.client.gui.widget.button.Button"
IMAGE_BUTTON = "net.minecraft.client.gui.widget.button.ImageButton"
TEXT_FIELD = "net.minecraft.client.gui.widget.TextFieldWidget"
IN_WORLD = ""
GAME_MODES = ("survival", "hardcore", "creative")
WORLD_TYPES = ("default", "superflat")
CREATIVE_TAB_SPECS = (
	("itemGroup.buildingBlocks", "Building Blocks"),
	("itemGroup.decorations", "Decorations"),
	("itemGroup.redstone", "Redstone"),
	("itemGroup.transportation", "Transportation"),
	("itemGroup.hotbar", "Saved Hotbars"),
	("itemGroup.search", "Search"),
	("itemGroup.misc", "Miscellaneous"),
	("itemGroup.food", "Foodstuffs"),
	("itemGroup.tools", "Tools"),
	("itemGroup.combat", "Combat"),
	("itemGroup.brewing", "Brewing"),
	("itemGroup.inventory", "Survival Inventory"),
)
CREATIVE_LEFT, CREATIVE_TOP = (WIDTH - 195) // 2, (HEIGHT - 136) // 2


def element(class_name, x0, y0, x1, y1, clickable=True, label=""):
	bounds = SimpleNamespace(startX=x0, startY=y0, endX=x1, endY=y1)
	return SimpleNamespace(className=class_name, bounds=bounds, clickable=clickable, label=label)


def button(label, x0, y0, x1, y1, clickable=True):
	return element(BUTTON, x0, y0, x1, y1, clickable, label)


def succeeded(wait_millis, **payload):
	"""The result of an action; the steps must always wait for actions to finish."""
	if wait_millis != ACTION_WAIT_MILLIS:
		raise AssertionError("Expected to wait {} ms, not {}".format(ACTION_WAIT_MILLIS, wait_millis))
	return OperationResult(operationId="1", state=OperationState.SUCCEEDED, payload=OperationPayload(**payload))


def failed(key, payload=None):
	return OperationResult(operationId="1", state=OperationState.FAILED, payload=payload,
			error=HarnessError(key=key, message=key, details={}))


def tab_rectangle(slot):
	column = slot % 6
	x = CREATIVE_LEFT + (141 if slot == 4 else 169 if slot == 5 else 195 - 28 * (6 - column) + 2 if slot == 11 else 29 * column)
	y = CREATIVE_TOP - 32 if slot < 6 else CREATIVE_TOP + 136
	return x, y, x + 28, y + 32


class FakeGame:
	"""Records every call in `calls` and keeps just enough game state for the flows the steps drive.

	`sequences` lists the step names of every sequence run. The game changes at once, so a wait step whose condition
	does not hold fails as timed out. A sequence is answered as unfinished `unfinished_answers` times before its
	result, as a long one is by the harness.
	"""

	def __init__(self, worlds=(), game_directory=None):
		self.screen_name = "MainMenuScreen"
		self.worlds = [dict(world) for world in worlds]
		self.game_directory = game_directory
		self.calls = []
		self.commands = []
		self.focus = None
		self.mouse = (0.0, 0.0)
		self.search = ""
		self.selected = None
		self.focused_field = None
		self.chat = ""
		self.create_name = ""
		self.create_mode = 0
		self.create_type = 0
		self.more_options = False
		self.current_world = None
		self.selected_tab = None
		self.selected_tab_id = "itemGroup.buildingBlocks"
		self.screenshot_count = 0
		self.sequences = []
		self.unfinished_answers = 0
		self._unfinished = {}

	# Harness calls.

	def isReady(self):
		return True

	def getScreen(self):
		return SimpleNamespace(screen=self.screen_name, elements=self._elements())

	def getCreativeTabs(self):
		tabs = []
		for slot, (identifier, name) in enumerate(CREATIVE_TAB_SPECS):
			bounds = None
			if self.screen_name == "CreativeScreen":
				x0, y0, x1, y1 = tab_rectangle(slot)
				bounds = SimpleNamespace(startX=x0, startY=y0, endX=x1, endY=y1)
			tabs.append(SimpleNamespace(id=identifier, name=name, page=0, bounds=bounds))
		return SimpleNamespace(tabs=tabs, selectedTabId=self.selected_tab_id, currentPage=0, pageCount=1)

	def setMousePosition(self, x, y, wait_millis):
		self.mouse = (x, y)
		return succeeded(wait_millis, mousePosition=MousePosition(x=x, y=y))

	def clickMouseButton(self, mouse_button, expected_position, wait_millis):
		self.calls.append(("click", self.mouse))
		self._click(*self.mouse)
		return succeeded(wait_millis, mouseButton=MouseButtonResult(cursorGrabbed=False))

	def clickKey(self, key, modifiers, wait_millis):
		self.calls.append(("key", key))
		before = self.screen_name
		self._key(key)
		return succeeded(wait_millis, input=InputResult(screenBefore=before, screenAfter=self.screen_name))

	def runSequence(self, steps, wait_millis):
		if wait_millis != ACTION_WAIT_MILLIS:
			raise AssertionError("Expected to wait {} ms, not {}".format(ACTION_WAIT_MILLIS, wait_millis))
		if not 1 <= len(steps) <= 100:
			raise AssertionError("A sequence needs 1 to 100 steps")
		names, outcomes, error = [], [], None
		for index, step in enumerate(steps):
			[(name, arguments)] = [(name, value) for name, value in vars(step).items() if value is not None]
			names.append(name)
			if error is not None:
				outcomes.append(SequenceStepResult(index=index, outcome=StepOutcome.SKIPPED))
				continue
			result = self._run_step(name, arguments)
			if result.state == OperationState.FAILED:
				error = result.error
				outcomes.append(SequenceStepResult(index=index, outcome=StepOutcome.FAILED, error=error))
			else:
				payload = StepPayload(**{field: value for field, value in vars(result.payload).items()
						if value is not None})
				outcomes.append(SequenceStepResult(index=index, outcome=StepOutcome.SUCCEEDED, payload=payload))
		self.sequences.append(names)
		result = OperationResult(operationId="sequence-{}".format(len(self.sequences)),
				state=OperationState.SUCCEEDED if error is None else OperationState.FAILED,
				payload=OperationPayload(sequence=SequenceResult(steps=outcomes)), error=error)
		return self._answer(result, self.unfinished_answers)

	def waitForOperation(self, operation_id, timeout_millis):
		if not 0 <= timeout_millis <= ACTION_WAIT_MILLIS:
			raise AssertionError("Unexpected wait of {} ms".format(timeout_millis))
		if operation_id not in self._unfinished:
			return failed(constants.ERROR_OPERATION_UNKNOWN)
		return self._answer(*self._unfinished[operation_id])

	def _answer(self, result, unfinished_answers):
		if not unfinished_answers:
			return result
		self._unfinished[result.operationId] = (result, unfinished_answers - 1)
		return OperationResult(operationId=result.operationId, state=OperationState.RUNNING)

	def _run_step(self, name, arguments):
		if name in ("awaitScreen", "awaitWorldLoaded", "awaitWorldUnloaded"):
			if not 1 <= arguments.timeoutMillis <= 600000:
				raise AssertionError("A wait step needs a timeout of 1 to 600000 ms")
			if name == "awaitScreen":
				met = self.screen_name == arguments.screen
			else:
				met = (self.current_world is not None) == (name == "awaitWorldLoaded")
			if not met:
				return failed(constants.ERROR_OPERATION_TIMEOUT)
			return succeeded(ACTION_WAIT_MILLIS,
					input=InputResult(screenBefore=self.screen_name, screenAfter=self.screen_name))
		if name == "clickKey":
			return self.clickKey(arguments.key, arguments.modifiers, ACTION_WAIT_MILLIS)
		if name == "typeText":
			return self.typeText(arguments.text, ACTION_WAIT_MILLIS)
		if name == "setWindowFocus":
			return self.setWindowFocus(arguments.focused, ACTION_WAIT_MILLIS)
		raise AssertionError("The fake game does not support the step {}".format(name))

	def typeText(self, text, wait_millis):
		self.calls.append(("type", text))
		if self.screen_name == IN_WORLD:
			return failed(constants.ERROR_INPUT_NO_TARGET)
		if self.screen_name == "ChatScreen":
			self.chat += text
		elif self.focused_field == "search":
			self.search += text
			self.selected = None
		elif self.focused_field == "name":
			self.create_name += text
		return succeeded(wait_millis, input=InputResult(screenBefore=self.screen_name, screenAfter=self.screen_name))

	def setWindowFocus(self, focused, wait_millis):
		self.focus = focused
		return succeeded(wait_millis, windowFocus=WindowFocusState(focused=focused, overridden=True))

	def takeScreenshot(self):
		self.screenshot_count += 1
		return b"screenshot %d" % self.screenshot_count

	# Screens.

	def _filtered(self):
		return [world for world in self.worlds if self.search.lower() in world["name"].lower()]

	def _elements(self):
		name = self.screen_name
		if name == "MainMenuScreen":
			labels = ("singleplayer", "multiplayer", "mods", "realms", "options", "quit")
			return [button(label, 113, 70 + 24 * index, 313, 90 + 24 * index) for index, label in enumerate(labels)] + [
					element(IMAGE_BUTTON, 90, 166, 110, 186, True, "language")]
		if name == "WorldSelectionScreen":
			result = [element(TEXT_FIELD, 113, 22, 313, 42, True, "search")]
			if self.selected is not None:
				result.append(button("play", 59, 188, 209, 208))
			result.append(button("create", 217, 188, 367, 208))
			if self.selected is not None:
				result += [button("edit", 59, 212, 131, 232), button("delete", 135, 212, 207, 232),
						button("recreate", 219, 212, 291, 232)]
			result.append(button("cancel", 295, 212, 367, 232))
			return result
		if name == "CreateWorldScreen":
			result = [element(TEXT_FIELD, 113, 60, 313, 80, True, "name")]
			if self.more_options:
				result += [button("structures", 58, 100, 208, 120), button("world_type", 218, 100, 368, 120)]
			else:
				result.append(button("game_mode", 58, 100, 208, 120))
			return result + [button("more", 138, 187, 288, 207), button("create_world", 58, 212, 208, 232),
					button("cancel", 218, 212, 368, 232)]
		if name == "IngameMenuScreen":
			return [button("back_to_game", 113, 40, 313, 60), button("save_and_quit", 113, 130, 313, 150)]
		if name == "CreativeScreen":
			return [element(TEXT_FIELD, CREATIVE_LEFT + 82, CREATIVE_TOP + 6, CREATIVE_LEFT + 162, CREATIVE_TOP + 15,
					True, "creative_search")]
		if name in (IN_WORLD, "ChatScreen"):
			return []
		return [button("done", 113, 212, 313, 232)]

	def _inside(self, found, x, y):
		bounds = found.bounds
		return bounds.startX <= x < bounds.endX and bounds.startY <= y < bounds.endY

	def _click(self, x, y):
		name = self.screen_name
		if name == "CreativeScreen":
			for slot, tab in enumerate(self.getCreativeTabs().tabs):
				if tab.bounds is not None and self._inside(tab, x, y):
					self.selected_tab = slot
					self.selected_tab_id = tab.id
			return
		if name == "WorldSelectionScreen" and 50 <= y < 50 + 36 * len(self._filtered()):
			self.selected = self._filtered()[int((y - 50) // 36)]["name"]
			return
		for found in self.getScreen().elements:
			if found.clickable and self._inside(found, x, y):
				self._press(found.label)
				return

	def _press(self, label):
		name = self.screen_name
		if name == "MainMenuScreen":
			self.screen_name = {"singleplayer": "WorldSelectionScreen", "multiplayer": "MultiplayerScreen",
					"mods": "GuiModList", "options": "OptionsScreen", "language": "LanguageScreen"}.get(label, name)
			self.focused_field = None
		elif name == "WorldSelectionScreen":
			if label == "search":
				self.focused_field = "search"
			elif label == "create":
				self.screen_name = "CreateWorldScreen"
				self.create_name, self.create_mode, self.create_type, self.more_options = "", 0, 0, False
				self.focused_field = None
			elif label == "play":
				self._enter(self.selected)
			elif label == "cancel":
				self.screen_name = "MainMenuScreen"
		elif name == "CreateWorldScreen":
			if label == "name":
				self.focused_field = "name"
			elif label == "game_mode":
				self.create_mode = (self.create_mode + 1) % len(GAME_MODES)
			elif label == "world_type":
				self.create_type = (self.create_type + 1) % len(WORLD_TYPES)
			elif label == "more":
				self.more_options = not self.more_options
			elif label == "create_world" and self.create_name.strip():
				self.worlds.append({"name": self.create_name, "mode": GAME_MODES[self.create_mode],
						"type": WORLD_TYPES[self.create_type]})
				if self.game_directory is not None:
					folder = self.game_directory / "saves" / self.create_name
					folder.mkdir(parents=True, exist_ok=True)
					(folder / "level.dat").write_bytes(b"data")
				self._enter(self.create_name)
			elif label == "cancel":
				self.screen_name = "WorldSelectionScreen"
		elif name == "IngameMenuScreen":
			if label == "back_to_game":
				self.screen_name = IN_WORLD
			elif label == "save_and_quit":
				self.screen_name = "MainMenuScreen"
				self.current_world = None
		elif label == "done":
			self.screen_name = "MainMenuScreen"

	def _enter(self, world_name):
		self.current_world = next(world for world in self.worlds if world["name"] == world_name)
		self.screen_name = IN_WORLD
		self.search, self.selected, self.focused_field = "", None, None

	def _key(self, key):
		name = self.screen_name
		if name == IN_WORLD:
			if key == KEY_T:
				self.screen_name, self.chat = "ChatScreen", ""
			elif key == KEY_ESCAPE:
				self.screen_name = "IngameMenuScreen"
			elif key == KEY_E and self.current_world["mode"] == "creative":
				self.screen_name = "CreativeScreen"
		elif name == "ChatScreen":
			if key == KEY_ENTER:
				self.commands.append(self.chat)
				self.screen_name = IN_WORLD
			elif key == KEY_ESCAPE:
				self.screen_name = IN_WORLD
		elif name == "CreativeScreen" and key in (KEY_ESCAPE, KEY_E):
			self.screen_name = IN_WORLD
		elif key == KEY_BACKSPACE:
			if self.focused_field == "search":
				self.search = self.search[:-1]
				self.selected = None
			elif self.focused_field == "name":
				self.create_name = self.create_name[:-1]
		elif key == KEY_ESCAPE:
			if name == "CreateWorldScreen":
				self.screen_name = "WorldSelectionScreen"
			elif name == "IngameMenuScreen":
				self.screen_name = IN_WORLD
			elif name != "MainMenuScreen":
				self.screen_name = "MainMenuScreen"
