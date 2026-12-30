package com.builtbroken.mc.testing.gameview;

import com.intellij.openapi.fileEditor.FileEditorManagerKeys;
import com.intellij.testFramework.LightVirtualFile;

/** Stands for the game view so it can be opened as an editor tab. */
class GameViewFile extends LightVirtualFile
{

	GameViewFile()
	{
		super("Minecraft");
		// A second copy of the tab would have nothing to show.
		putUserData(FileEditorManagerKeys.FORBID_TAB_SPLIT, true);
	}
}
