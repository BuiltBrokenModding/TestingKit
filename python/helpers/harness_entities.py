"""Find the entities around the local player, without screenshots."""

if __package__:
	from ..client.testkit_harness.ttypes import EntityScanRequest, Vec3d
else:
	from testkit_harness.ttypes import EntityScanRequest, Vec3d


# A wider cube would pass the harness limit of 512 blocks per horizontal side
MAX_SEARCH_RADIUS = 256
MAX_SCAN_RESULTS = 32768


class HarnessEntities:
	def __init__(self, harness):
		self.harness = harness

	def find_entities(self, keys=None, radius=8, names=None, properties=None):
		"""Entities in a cube around the local player's feet, nearest first; the player is left out.

		`keys` are entity registry names, `names` the names shown in game and `properties` values that
		`EntityInfo.properties` must have.
		"""
		if not 0 < radius <= MAX_SEARCH_RADIUS:
			raise ValueError("radius must be above 0 and at most {}".format(MAX_SEARCH_RADIUS))
		player = self.harness.getEntity("")
		center = player.position
		result = self.harness.scanEntities(EntityScanRequest(
				start=Vec3d(center.x - radius, center.y - radius, center.z - radius),
				end=Vec3d(center.x + radius, center.y + radius, center.z + radius),
				keys=None if keys is None else list(keys), names=None if names is None else list(names),
				properties=properties, maxResults=MAX_SCAN_RESULTS))
		return [entity for entity in result.entities if entity.uuid != player.uuid]

	def find_entity(self, keys=None, radius=8, names=None, properties=None):
		"""The nearest entity of `find_entities`, or None."""
		found = self.find_entities(keys, radius, names, properties)
		return found[0] if found else None
