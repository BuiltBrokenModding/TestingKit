import unittest
from types import SimpleNamespace
from unittest import mock

from fake_game import FakeGame, button
from harness_driver import HarnessDriver
from harness_steps import HarnessSteps


class PagedCreativeTabsGame(FakeGame):

	def __init__(self):
		super().__init__()
		self.screen_name = "CreativeScreen"
		self.current_page = 0
		self.selected_tab_id = "vanilla:tab_0"
		self.tab_specs = [("vanilla:tab_{}".format(index), "Vanilla Tab {}".format(index), 0)
				for index in range(12)]
		self.tab_specs += [("example:tab_{}".format(index), "Mod Tab {}".format(index), index // 10 + 1)
				for index in range(40)]

	def getCreativeTabs(self):
		tabs = []
		for index, (identifier, name, page) in enumerate(self.tab_specs):
			bounds = None
			if page == self.current_page or index in (5, 11):
				slot = index if page == 0 or index in (5, 11) else (index - 12) % 10
				x = 20 + slot % 5 * 30
				y = 20 + slot // 5 * 36
				bounds = SimpleNamespace(startX=x, startY=y, endX=x + 28, endY=y + 32)
			tabs.append(SimpleNamespace(id=identifier, name=name, page=page, bounds=bounds))
		page_count = max(1, (len(self.tab_specs) - 12 + 9) // 10 + 1)
		return SimpleNamespace(tabs=tabs, selectedTabId=self.selected_tab_id, currentPage=self.current_page,
				pageCount=page_count)

	def _elements(self):
		result = super()._elements()
		if self.screen_name == "CreativeScreen":
			for label, x in (("<", 370), (">", 395)):
				control = button(label, x, 20, x + 20, 40)
				control.content = SimpleNamespace(text=label)
				result.append(control)
		return result

	def _click(self, x, y):
		if self.screen_name == "CreativeScreen":
			for control in self._elements()[-2:]:
				if self._inside(control, x, y):
					self.current_page += -1 if control.content.text == "<" else 1
					return
			for tab in self.getCreativeTabs().tabs:
				if tab.bounds is not None and tab.bounds.startX <= x < tab.bounds.endX \
						and tab.bounds.startY <= y < tab.bounds.endY:
					self.selected_tab_id = tab.id
					return
			return
		super()._click(x, y)


class CreativeTabNavigationTest(unittest.TestCase):

	def setUp(self):
		patcher = mock.patch("time.sleep")
		patcher.start()
		self.addCleanup(patcher.stop)
		self.game = PagedCreativeTabsGame()
		self.steps = HarnessSteps(self.game, HarnessDriver(self.game, ".", pause=0))

	def test_selects_a_tab_by_display_name_across_many_pages(self):
		self.steps.select_creative_tab("Mod Tab 39")

		self.assertEqual("example:tab_39", self.game.selected_tab_id)
		self.assertEqual(4, self.game.current_page)

	def test_selects_a_tab_by_stable_id(self):
		self.steps.select_creative_tab("example:tab_12")

		self.assertEqual("example:tab_12", self.game.selected_tab_id)
		self.assertEqual(2, self.game.current_page)

	def test_uses_a_tab_bound_that_remains_visible_on_another_page(self):
		self.game.current_page = 4

		self.steps.select_creative_tab("vanilla:tab_5")

		self.assertEqual("vanilla:tab_5", self.game.selected_tab_id)
		self.assertEqual(4, self.game.current_page)

	def test_rejects_an_ambiguous_display_name(self):
		self.game.tab_specs.append(("other:duplicate", "Mod Tab 39", 4))

		with self.assertRaises(ValueError):
			self.steps.select_creative_tab("Mod Tab 39")

	def test_reports_a_missing_tab_name(self):
		with self.assertRaises(LookupError):
			self.steps.select_creative_tab("not:a-tab")


if __name__ == "__main__":
	unittest.main()