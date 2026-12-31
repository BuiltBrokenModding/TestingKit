"""Reusable, verifiable steps for driving the Minecraft 1.14.4 client through the harness.

Each step does one thing a player does, such as opening a menu item, creating or entering a world, running chat
commands or picking a creative tab. It waits for the screen it expects and records a named pass or fail in the
`CheckReport` it was given, so a check script is a short list of steps and the report says which one broke.

The steps only talk to the harness, so they work the same against a local `runClient` (see `client_suite`) and against
a container. Button positions are found by reading order and screen geometry as in vanilla 1.14.4, so a mod that adds
buttons to these screens may need its own lookup.
"""

import time
from dataclasses import dataclass

if __package__:
	from ..client.harness_client import ACTION_WAIT_MILLIS, require_success, run_sequence
	from ..client.testkit_harness import constants as error_keys
	from ..client.testkit_harness.ttypes import (AwaitScreenStep, AwaitWorldStep, ClickKeyStep, HarnessFailure,
		SequenceStep, SetWindowFocusStep, TypeTextStep)
	from .harness_driver import (KEY_BACKSPACE, KEY_E, KEY_ENTER, KEY_ESCAPE, KEY_T, MAIN_MENU_SCREEN, clickable_buttons,
		clickable_widgets, element_center, text_fields)
	from .harness_sections import section
	from .harness_worlds import list_worlds, world_exists
else:
	from harness_client import ACTION_WAIT_MILLIS, require_success, run_sequence
	from testkit_harness import constants as error_keys
	from testkit_harness.ttypes import (AwaitScreenStep, AwaitWorldStep, ClickKeyStep, HarnessFailure, SequenceStep,
		SetWindowFocusStep, TypeTextStep)
	from harness_driver import (KEY_BACKSPACE, KEY_E, KEY_ENTER, KEY_ESCAPE, KEY_T, MAIN_MENU_SCREEN, clickable_buttons,
		clickable_widgets, element_center, text_fields)
	from harness_sections import section
	from harness_worlds import list_worlds, world_exists


IN_WORLD_SCREEN = ""
WORLD_SELECTION_SCREEN = "WorldSelectionScreen"
CREATE_WORLD_SCREEN = "CreateWorldScreen"
PAUSE_MENU_SCREEN = "IngameMenuScreen"
CREATIVE_SCREEN = "CreativeScreen"

# Main menu items: (screen the item opens, "button" for a text button by reading order or "icon" for an icon button
# counted from the left, index). Reading order is Singleplayer, Multiplayer, Mods, Realms, Options, Quit.
MAIN_MENU_ITEMS = {
	"singleplayer": (WORLD_SELECTION_SCREEN, "button", 0),
	"multiplayer": ("MultiplayerScreen", "button", 1),
	"mods": ("GuiModList", "button", 2),
	"options": ("OptionsScreen", "button", 4),
	"language": ("LanguageScreen", "icon", 0),
}

# Create World screen: Game Mode cycles Survival, Hardcore, Creative; World Type cycles Default, Superflat.
GAME_MODE_CLICKS = {"survival": 0, "hardcore": 1, "creative": 2}
WORLD_TYPE_CLICKS = {"default": 0, "superflat": 1}
WORLD_NAME_MAX_LENGTH = 32

# Run in this order: force the state first, then freeze it.
PEACEFUL_DAY_COMMANDS = (
	"/gamemode creative",
	"/difficulty peaceful",
	"/time set day",
	"/gamerule doDaylightCycle false",
	"/weather clear",
	"/gamerule doWeatherCycle false",
)

# A point inside the first row of the world list.
WORLD_LIST_FIRST_ROW_Y = 66
NEUTRAL_MOUSE_POSITION = (2.0, 2.0)
# The longest the harness lets a wait step of a sequence take.
MAX_AWAIT_MILLIS = 600_000

# Creative inventory geometry in GUI-scaled pixels, relative to the top-left corner of the inventory.
CREATIVE_SEARCH_FIELD_OFFSET = (82, 6)
FIRST_ITEM_SLOT = (9, 18)
HOTBAR_FIRST_SLOT = (9, 112)
SLOT_SIZE = 18


@dataclass(frozen=True)
class WorldSettings:
	"""What `HarnessSteps.create_world` asks the Create World screen for.

	`game_mode` is `survival`, `hardcore` or `creative`; `world_type` is `default` or `superflat`. The name is at most 32
	characters, the length the game's name box accepts.
	"""

	name: str
	game_mode: str = "creative"
	world_type: str = "superflat"

	def __post_init__(self):
		if not isinstance(self.name, str) or not self.name.strip() or len(self.name) > WORLD_NAME_MAX_LENGTH:
			raise ValueError("World name must be 1 to {} characters".format(WORLD_NAME_MAX_LENGTH))
		if self.game_mode not in GAME_MODE_CLICKS:
			raise ValueError("Game mode must be one of {}".format(", ".join(GAME_MODE_CLICKS)))
		if self.world_type not in WORLD_TYPE_CLICKS:
			raise ValueError("World type must be one of {}".format(", ".join(WORLD_TYPE_CLICKS)))


def menu_target(screen, kind, index):
	"""The clickable element for a menu item: a text button by reading order, or an icon button from the left."""
	if kind == "button":
		return clickable_buttons(screen)[index]
	icons = [element for element in clickable_widgets(screen) if element.className.endswith("ImageButton")]
	return sorted(icons, key=lambda element: element.bounds.startX)[index]


def _bottom_row(screen):
	widgets = clickable_widgets(screen)
	if not widgets:
		raise RuntimeError("Screen {!r} has no clickable widgets".format(screen.screen))
	bottom = max(widget.bounds.startY for widget in widgets)
	return [widget for widget in widgets if widget.bounds.startY == bottom]


def bottom_right_button(screen):
	"""The rightmost clickable widget of the bottom row; Back, Cancel, Done or Save and Quit on most screens."""
	return max(_bottom_row(screen), key=lambda widget: widget.bounds.startX)


def bottom_left_button(screen):
	"""The leftmost clickable widget of the bottom row; Create New World on the Create World screen."""
	return min(_bottom_row(screen), key=lambda widget: widget.bounds.startX)


def top_buttons(screen):
	"""The clickable text buttons in the first button row, left to right."""
	buttons = clickable_buttons(screen)
	if not buttons:
		raise RuntimeError("Screen {!r} has no clickable buttons".format(screen.screen))
	first = buttons[0].bounds.startY
	return [button for button in buttons if button.bounds.startY == first]


def gui_origin_from_search_field(search_field):
	"""Top-left corner of the creative inventory, derived from where its search box is placed."""
	bounds = search_field.bounds
	return bounds.startX - CREATIVE_SEARCH_FIELD_OFFSET[0], bounds.startY - CREATIVE_SEARCH_FIELD_OFFSET[1]


def slot_center(gui_left, gui_top, first_slot, column, row=0):
	"""Centre of an inventory slot in GUI-scaled pixels; `first_slot` is the offset of the first slot of the grid."""
	return (gui_left + first_slot[0] + column * SLOT_SIZE + SLOT_SIZE // 2,
			gui_top + first_slot[1] + row * SLOT_SIZE + SLOT_SIZE // 2)


def _timeout_millis(seconds):
	return max(1, min(int(seconds * 1000), MAX_AWAIT_MILLIS))


def _key_step(key):
	return SequenceStep(clickKey=ClickKeyStep(key=key, modifiers=0))


def _screen_step(name, timeout):
	return SequenceStep(awaitScreen=AwaitScreenStep(screen=name, timeoutMillis=_timeout_millis(timeout)))


class HarnessSteps:
	"""Verifiable player-level steps on one connected harness.

	`harness` is a connected `HarnessClient`, `driver` a `HarnessDriver` for it. With a `report`, every step records
	checks; without one the steps only act. `game_directory` is the host folder holding the client's `saves`, which
	lets `enter_world` decide from files whether a world exists; without it the world list in the game decides. With
	`screenshots` the steps that pass through an interesting screen save a screenshot of it.
	"""

	def __init__(self, harness, driver, report=None, game_directory=None, screenshots=False):
		self.harness = harness
		self.driver = driver
		self.report = report
		self.game_directory = game_directory
		self.screenshots = screenshots

	# Recording.

	def _check(self, description, condition, detail=""):
		if self.report is not None:
			return self.report.check(description, condition, detail)
		return bool(condition)

	def _note(self, key, value):
		if self.report is not None:
			self.report.note(key, value)

	def _shoot(self, name):
		if self.screenshots:
			self.driver.screenshot(name)

	def _sequence(self, *steps):
		"""Run steps in the game; a wait that runs out of time raises `TimeoutError`."""
		try:
			return run_sequence(self.harness, steps)
		except HarnessFailure as failure:
			if failure.error.key == error_keys.ERROR_OPERATION_TIMEOUT:
				raise TimeoutError(failure.error.message) from failure
			raise

	def _await_screen(self, name, timeout):
		self._sequence(_screen_step(name, timeout))
		return self.harness.getScreen()

	def _screen_or_current(self, name, timeout):
		"""Wait for a screen, but report where the game is instead of raising when it never arrives."""
		try:
			return self._await_screen(name, timeout)
		except TimeoutError:
			return self.harness.getScreen()

	# Main menu.

	def wait_for_main_menu(self, timeout=60):
		"""Wait for the title screen, for example after the client starts or a world is left."""
		screen = self.driver.wait_for_screen(MAIN_MENU_SCREEN, timeout=timeout)
		self._check("the game is on the main menu", screen.screen == MAIN_MENU_SCREEN, screen.screen)
		return screen

	def open_main_menu_item(self, name, timeout=15):
		"""Click a main menu item (`MAIN_MENU_ITEMS`) and return the screen that is showing afterwards."""
		if name not in MAIN_MENU_ITEMS:
			raise ValueError("Main menu item must be one of {}".format(", ".join(MAIN_MENU_ITEMS)))
		expected, kind, index = MAIN_MENU_ITEMS[name]
		with section(self.harness, "Open menu: {}".format(name)):
			screen = self._await_screen(MAIN_MENU_SCREEN, timeout)
			self.driver.click_element(menu_target(screen, kind, index))
			opened = self._screen_or_current(expected, timeout)
			self._check("{} opens {}".format(name, expected), opened.screen == expected, opened.screen)
		return opened

	def close_screen(self, how="escape"):
		"""Leave the active screen with the Escape key (`escape`) or its bottom-right button (`button`)."""
		if how not in ("escape", "button"):
			raise ValueError("Close a screen with 'escape' or 'button'")
		if how == "escape":
			self.driver.press(KEY_ESCAPE)
		else:
			self.driver.click_element(bottom_right_button(self.harness.getScreen()))

	def return_to_main_menu(self, how="escape", timeout=15):
		"""Close the active screen and confirm the main menu is back; presses Escape once more when it is not."""
		self.close_screen(how)
		back = self._screen_or_current(MAIN_MENU_SCREEN, timeout)
		self._check("closing with {} returns to the main menu".format(how), back.screen == MAIN_MENU_SCREEN,
				back.screen)
		if back.screen != MAIN_MENU_SCREEN:
			self.driver.press(KEY_ESCAPE)
			self._screen_or_current(MAIN_MENU_SCREEN, timeout)
		return back

	# World list.

	def open_world_list(self, timeout=30):
		"""From the main menu, open the Singleplayer world list."""
		return self.open_main_menu_item("singleplayer", timeout=timeout)

	def _world_list(self):
		screen = self.harness.getScreen()
		return screen if screen.screen == WORLD_SELECTION_SCREEN else self.open_world_list()

	def saved_worlds(self):
		"""Names of the worlds saved in the game folder; needs `game_directory`."""
		return list_worlds(self._require_game_directory())

	def world_saved(self, name):
		"""True when the game folder holds a saved world with this name; needs `game_directory`."""
		return world_exists(self._require_game_directory(), name)

	def _require_game_directory(self):
		if self.game_directory is None:
			raise ValueError("This step needs the steps to be built with a game_directory")
		return self.game_directory

	def select_first_world(self, selection=None):
		"""Click the first row of the world list; True when that selected a world (more buttons become clickable).

		No world may be selected before the call, which is the case after the list is opened or its search text changes.
		"""
		selection = self._world_list() if selection is None else selection
		before = len(clickable_buttons(self.harness.getScreen()))
		create = top_buttons(selection)[-1]
		self.driver.click_at(create.bounds.startX - 4, WORLD_LIST_FIRST_ROW_Y)
		return len(clickable_buttons(self.harness.getScreen())) > before

	def _type_in_search(self, text):
		selection = self._world_list()
		self.driver.click_element(text_fields(selection)[0])
		self.driver.type_text(text)

	def _erase(self, length):
		"""Press Backspace `length` times in the focused text box."""
		for _ in range(length):
			self._click_key(KEY_BACKSPACE)

	def _click_key(self, key):
		require_success(self.harness.clickKey(key, 0, ACTION_WAIT_MILLIS), "clickKey")

	def world_listed(self, name):
		"""True when the open world list shows a world whose name contains `name`; the search box is emptied again.

		The check is the game's own search: it types the name and sees whether the first row can be selected, so it works
		without access to the game folder. A longer world name that contains `name` also counts.
		"""
		self._type_in_search(name)
		found = self.select_first_world()
		self._erase(len(name))
		return found

	def play_world(self, name):
		"""Search the world list for `name`, select it and click Play Selected World; the world then loads.

		Raises LookupError when no world matches. Use `wait_in_world` to wait for the load.
		"""
		with section(self.harness, "Open world"):
			self._play_world(name)

	def _play_world(self, name):
		self._type_in_search(name)
		if not self.select_first_world():
			self._erase(len(name))
			raise LookupError("The world list has no world named {!r}".format(name))
		play = top_buttons(self.harness.getScreen())[0]
		create = top_buttons(self.harness.getScreen())[-1]
		self._check("Play Selected World is left of Create New World", play.bounds.startX < create.bounds.startX)
		self.click_that_loads_a_world(play)

	def create_world(self, settings, selection=None):
		"""From the world list, fill in the Create World screen for `settings` and click Create New World."""
		with section(self.harness, "Create world"):
			self._create_world(settings, selection)

	def _create_world(self, settings, selection):
		selection = self._world_list() if selection is None else selection
		driver, harness = self.driver, self.harness
		driver.click_element(top_buttons(selection)[0])
		screen = self._await_screen(CREATE_WORLD_SCREEN, 30)
		self._check("Create New World opens the create screen", screen.screen == CREATE_WORLD_SCREEN)

		driver.click_element(text_fields(screen)[0])
		self._erase(WORLD_NAME_MAX_LENGTH)
		driver.type_text(settings.name)

		buttons = clickable_buttons(screen)
		game_mode, more_options = buttons[0], buttons[1]
		for _ in range(GAME_MODE_CLICKS[settings.game_mode]):
			driver.click_element(game_mode)
		world_type_clicks = WORLD_TYPE_CLICKS[settings.world_type]
		if world_type_clicks:
			driver.click_element(more_options)
			top_row = clickable_buttons(harness.getScreen())
			first_y = top_row[0].bounds.startY
			world_type = max((b for b in top_row if b.bounds.startY == first_y), key=lambda b: b.bounds.startX)
			for _ in range(world_type_clicks):
				driver.click_element(world_type)
		self._shoot("create_world_options")
		self.click_that_loads_a_world(bottom_left_button(harness.getScreen()))

	def click_that_loads_a_world(self, element):
		"""Click a button that starts the integrated server.

		Loading the world can hold the client thread for longer than the harness waits for the click, so the click may
		be answered as unfinished even though it worked. That is recorded as a note and the caller waits for the world
		screen, which is what proves the click took effect. A failed click is raised.
		"""
		x, y = element_center(element)
		self.driver.move_to(x, y)
		try:
			self.driver.click(x, y)
		except TimeoutError as unfinished:
			self._note("worldLoadClick", "the click was unfinished while the world loaded: {}".format(unfinished))

	def wait_in_world(self, timeout=300):
		"""Wait until the world is loaded and showing, then fake window focus so it does not pause."""
		loaded = AwaitWorldStep(timeoutMillis=_timeout_millis(timeout))
		self._sequence(SequenceStep(awaitWorldLoaded=loaded), _screen_step(IN_WORLD_SCREEN, timeout),
				SequenceStep(setWindowFocus=SetWindowFocusStep(focused=True)))
		self._check("a world is showing", self.driver.screen_name() == IN_WORLD_SCREEN)

	def enter_world(self, settings, create_if_missing=True, timeout=300):
		"""Open the world `settings.name`, creating it first when it does not exist; returns `created` or `opened`.

		Whether the world exists is read from the game folder when `game_directory` is known, otherwise from the world list.
		Raises LookupError when it is missing and `create_if_missing` is false.
		"""
		with section(self.harness, "World Setup: {}".format(settings.name)):
			return self._enter_world(settings, create_if_missing, timeout)

	def _enter_world(self, settings, create_if_missing, timeout):
		selection = self._world_list()
		present = self.world_saved(settings.name) if self.game_directory is not None else self.world_listed(settings.name)
		if present:
			outcome = "opened"
			self.play_world(settings.name)
		elif create_if_missing:
			outcome = "created"
			self.create_world(settings, selection)
		else:
			raise LookupError("The world {!r} does not exist".format(settings.name))
		self.wait_in_world(timeout=timeout)
		self._check("world {!r} was {}".format(settings.name, outcome), True)
		return outcome

	# In a world.

	def run_chat_command(self, command):
		"""Open chat, type `command` and send it."""
		self._sequence(_key_step(KEY_T), _screen_step("ChatScreen", 15),
				SequenceStep(typeText=TypeTextStep(text=command)), _key_step(KEY_ENTER),
				_screen_step(IN_WORLD_SCREEN, 15))

	def run_chat_commands(self, commands=PEACEFUL_DAY_COMMANDS):
		"""Send each chat command in order and confirm chat closed again; the default set makes a calm, still day."""
		commands = tuple(commands)
		with section(self.harness, "Chat commands"):
			for command in commands:
				self.run_chat_command(command)
			self._check("chat commands were sent and chat closed", self.driver.screen_name() == IN_WORLD_SCREEN,
					"{} commands".format(len(commands)))

	def turn_off_weather(self, dimension_id):
		"""Stop weather changes in the explicitly selected server dimension; returns the `GameRuleResult`."""
		return self._set_game_rule(dimension_id, "doWeatherCycle", "false")

	def turn_off_day_cycle(self, dimension_id):
		"""Stop the day and night cycle in the explicitly selected server dimension; returns the `GameRuleResult`."""
		return self._set_game_rule(dimension_id, "doDaylightCycle", "false")

	def _set_game_rule(self, dimension_id, rule, value):
		result = self.harness.setGameRule(dimension_id, rule, value, ACTION_WAIT_MILLIS)
		return require_success(result, "setGameRule").gameRule

	def save_and_quit(self, timeout=120):
		"""Open the pause menu and Save and Quit to Title; waits for the main menu."""
		with section(self.harness, "Save and quit"):
			self._sequence(_key_step(KEY_ESCAPE), _screen_step(PAUSE_MENU_SCREEN, 15))
			pause = self.harness.getScreen()
			self._shoot("pause_menu")
			self.driver.click_element(bottom_right_button(pause))
			unloaded = AwaitWorldStep(timeoutMillis=_timeout_millis(timeout))
			self._sequence(SequenceStep(awaitWorldUnloaded=unloaded), _screen_step(MAIN_MENU_SCREEN, timeout))
			self._check("saved and returned to the title screen", self.driver.screen_name() == MAIN_MENU_SCREEN)

	def open_creative_inventory(self, timeout=30):
		"""Press E in a creative world; returns the inventory's top-left corner in GUI-scaled pixels."""
		with section(self.harness, "Open inventory"):
			self._sequence(_key_step(KEY_E), _screen_step(CREATIVE_SCREEN, timeout))
			screen = self.harness.getScreen()
			self._check("E opens the creative inventory", screen.screen == CREATIVE_SCREEN)
			fields = text_fields(screen)
			if not fields:
				raise RuntimeError("The creative screen has no search field to measure the inventory from")
			origin = gui_origin_from_search_field(fields[0])
			self._note("creativeOrigin", list(origin))
			return origin

	def select_creative_tab(self, name, timeout=30):
		"""Select a creative tab by its stable ID or unambiguous localized name, navigating Forge pages as needed."""
		if not isinstance(name, str) or not name.strip():
			raise ValueError("Creative tab name or ID must be a non-empty string")
		if timeout <= 0:
			raise ValueError("Creative tab navigation timeout must be positive")
		with section(self.harness, "Select tab: {}".format(name)):
			deadline = time.monotonic() + timeout
			while True:
				snapshot = self.harness.getCreativeTabs()
				tab = self._resolve_creative_tab(snapshot.tabs, name)
				if snapshot.pageCount < 1 or snapshot.currentPage < 0 or snapshot.currentPage >= snapshot.pageCount:
					raise RuntimeError("The creative tab snapshot has an invalid page range")
				if tab.page < 0 or tab.page >= snapshot.pageCount:
					raise RuntimeError("Creative tab {!r} reports an invalid page".format(tab.id))
				if snapshot.selectedTabId == tab.id and tab.bounds is not None:
					return tab
				if tab.bounds is not None:
					self.driver.click_element(tab)
					self._move_mouse_to_neutral_position()
					selected = self._wait_for_creative_tabs(deadline, selected_tab_id=tab.id)
					return self._resolve_creative_tab(selected.tabs, name)
				if tab.page == snapshot.currentPage:
					raise RuntimeError("Creative tab {!r} is on the current page but has no clickable bounds".format(tab.id))
				if time.monotonic() >= deadline:
					raise TimeoutError("Timed out navigating to creative tab {!r}".format(tab.id))
				direction = ">" if tab.page > snapshot.currentPage else "<"
				screen = self.harness.getScreen()
				if screen.screen != CREATIVE_SCREEN:
					raise RuntimeError("Creative tab navigation requires CreativeScreen, found {!r}".format(screen.screen))
				controls = [button for button in clickable_buttons(screen)
						if button.content is not None and button.content.text == direction]
				if not controls:
					raise RuntimeError("CreativeScreen has no clickable {!r} page control".format(direction))
				self.driver.click_element(controls[0])
				self._wait_for_creative_tabs(deadline, page=snapshot.currentPage + (1 if direction == ">" else -1))

	@staticmethod
	def _resolve_creative_tab(tabs, name):
		id_matches = [tab for tab in tabs if tab.id == name]
		if len(id_matches) == 1:
			return id_matches[0]
		if len(id_matches) > 1:
			raise ValueError("Creative tab ID {!r} is not unique".format(name))
		name_matches = [tab for tab in tabs if isinstance(tab.name, str) and tab.name.casefold() == name.casefold()]
		if len(name_matches) == 1:
			return name_matches[0]
		if len(name_matches) > 1:
			raise ValueError("Creative tab name {!r} is ambiguous; use its stable ID".format(name))
		raise LookupError("No creative tab matches {!r}".format(name))

	def _wait_for_creative_tabs(self, deadline, selected_tab_id=None, page=None):
		while True:
			snapshot = self.harness.getCreativeTabs()
			if (selected_tab_id is not None and snapshot.selectedTabId == selected_tab_id) \
					or (page is not None and snapshot.currentPage == page):
				return snapshot
			if time.monotonic() >= deadline:
				description = "tab {!r}".format(selected_tab_id) if selected_tab_id is not None else "page {}".format(page)
				raise TimeoutError("Timed out waiting for creative {}".format(description))
			time.sleep(0.05)

	def _move_mouse_to_neutral_position(self):
		result = self.harness.setMousePosition(*NEUTRAL_MOUSE_POSITION, ACTION_WAIT_MILLIS)
		require_success(result, "setMousePosition")

	def close_creative_inventory(self, timeout=15):
		"""Press Escape and wait for the world view."""
		with section(self.harness, "Close inventory"):
			self._sequence(_key_step(KEY_ESCAPE), _screen_step(IN_WORLD_SCREEN, timeout))
