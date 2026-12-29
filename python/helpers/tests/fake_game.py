"""A stand-in for the harness-driven 1.14.4 client, so the reusable steps can be tested without starting Minecraft.

`FakeGame` offers the `HarnessClient` calls the steps use (`getScreen`, mouse, keyboard, `typeText`, screenshots) and
moves between the same screens, with the same layout rules, that the live checks rely on: a main menu with text buttons
in reading order, a world list with a search box, the create-world screen, in-world chat, the pause menu and the
creative inventory. Positions are GUI-scaled pixels on a 427x240 screen.
"""

from types import SimpleNamespace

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
CREATIVE_LEFT, CREATIVE_TOP = (WIDTH - 195) // 2, (HEIGHT - 136) // 2


def element(class_name, x0, y0, x1, y1, clickable=True, label=""):
	bounds = SimpleNamespace(startX=x0, startY=y0, endX=x1, endY=y1)
	return SimpleNamespace(className=class_name, bounds=bounds, clickable=clickable, label=label)


def button(label, x0, y0, x1, y1, clickable=True):
	return element(BUTTON, x0, y0, x1, y1, clickable, label)


def tab_rectangle(slot):
	column = slot % 6
	x = CREATIVE_LEFT + (141 if slot == 4 else 169 if slot == 5 else 195 - 28 * (6 - column) + 2 if slot == 11 else 29 * column)
	y = CREATIVE_TOP - 32 if slot < 6 else CREATIVE_TOP + 136
	return x, y, x + 28, y + 32


class FakeGame:
	"""Records every call in `calls` and keeps just enough game state for the flows the steps drive."""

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
		self.screenshot_count = 0

	# Harness calls.

	def isReady(self):
		return True

	def getScreen(self):
		return SimpleNamespace(screen=self.screen_name, elements=self._elements())

	def setMousePosition(self, x, y):
		self.mouse = (x, y)

	def clickMouseButton(self, mouse_button, expected_position=None):
		self.calls.append(("click", self.mouse))
		self._click(*self.mouse)
		return SimpleNamespace(cursorGrabbed=False)

	def clickKey(self, key, modifiers=0):
		self.calls.append(("key", key))
		self._key(key)

	def typeText(self, text):
		self.calls.append(("type", text))
		if self.screen_name == "ChatScreen":
			self.chat += text
		elif self.focused_field == "search":
			self.search += text
			self.selected = None
		elif self.focused_field == "name":
			self.create_name += text

	def setWindowFocus(self, focused):
		self.focus = focused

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
			for slot in range(12):
				x0, y0, x1, y1 = tab_rectangle(slot)
				if x0 <= x < x1 and y0 <= y < y1:
					self.selected_tab = slot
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
