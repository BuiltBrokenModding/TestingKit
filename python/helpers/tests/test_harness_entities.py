import unittest
from types import SimpleNamespace

from harness_entities import HarnessEntities
from testkit_harness.ttypes import EntityInfo, Vec3d


class FakeEntityGame:
	"""Returns the player and a pig for every scan, and keeps the request."""

	def __init__(self, entities):
		self.player = EntityInfo(uuid="player", position=Vec3d(10.5, 4.0, -2.5))
		self.entities = entities
		self.request = None

	def getEntity(self, entity):
		return self.player

	def scanEntities(self, request):
		self.request = request
		return SimpleNamespace(entities=[self.player] + self.entities)


class HarnessEntitiesTest(unittest.TestCase):
	def setUp(self):
		self.pig = EntityInfo(uuid="pig")
		self.game = FakeEntityGame([self.pig])
		self.entities = HarnessEntities(self.game)

	def test_find_entities_searches_a_cube_around_the_player(self):
		self.entities.find_entities(radius=2)

		self.assertEqual((self.game.request.start, self.game.request.end),
				(Vec3d(8.5, 2.0, -4.5), Vec3d(12.5, 6.0, -0.5)))

	def test_find_entities_passes_the_filters(self):
		self.entities.find_entities(keys=("pig",), names=("Bacon",), properties={"health": "10.0"})

		request = self.game.request
		self.assertEqual((request.keys, request.names, request.properties), (["pig"], ["Bacon"], {"health": "10.0"}))

	def test_find_entities_leaves_out_the_player(self):
		self.assertEqual(self.entities.find_entities(), [self.pig])

	def test_find_entity_returns_none_without_a_match(self):
		self.game.entities = []

		self.assertIsNone(self.entities.find_entity())

	def test_find_entities_rejects_a_radius_the_harness_cannot_search(self):
		with self.assertRaises(ValueError):
			self.entities.find_entities(radius=257)


if __name__ == "__main__":
	unittest.main()
