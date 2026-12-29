from pathlib import Path

from setuptools import setup


PROJECT_ROOT = Path(__file__).parent


def read_property(name):
	for line in (PROJECT_ROOT / "gradle.properties").read_text(encoding="utf-8").splitlines():
		key, separator, value = line.partition("=")
		if separator and key == name:
			return value.strip()
	raise ValueError("Missing {} in gradle.properties".format(name))


def read_requirements():
	return [
		line.strip()
		for line in (PROJECT_ROOT / "python" / "requirements.txt").read_text(encoding="utf-8").splitlines()
		if line.strip() and not line.lstrip().startswith("#")
	]


setup(
	name="builtbroken-mc-testkit",
	version=read_property("version"),
	description="Python client and helpers for the BuiltBroken Minecraft TestKit harness",
	long_description=(PROJECT_ROOT / "docs" / "harness" / "python-helpers.md").read_text(encoding="utf-8"),
	long_description_content_type="text/markdown",
	packages=[
		"builtbroken_testkit",
		"builtbroken_testkit.client",
		"builtbroken_testkit.client.testkit_harness",
		"builtbroken_testkit.helpers",
	],
	package_dir={
		"builtbroken_testkit": "python",
		"builtbroken_testkit.client": "python/client",
		"builtbroken_testkit.client.testkit_harness": "python/client/generated/testkit_harness",
		"builtbroken_testkit.helpers": "python/helpers",
	},
	python_requires=">=3.8",
	install_requires=read_requirements(),
	zip_safe=False,
)