package com.builtbroken.mc.testing.gameview;

import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.fileEditor.FileEditorPolicy;
import com.intellij.openapi.fileEditor.FileEditorProvider;
import com.intellij.openapi.fileEditor.FileEditorState;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.UserDataHolderBase;
import com.intellij.openapi.vfs.VirtualFile;
import java.awt.BorderLayout;
import java.beans.PropertyChangeListener;
import javax.swing.JComponent;
import javax.swing.JPanel;
import org.jetbrains.annotations.NotNull;

public class GameViewEditorProvider implements FileEditorProvider, DumbAware
{

	@Override
	public boolean accept(@NotNull Project project, @NotNull VirtualFile file)
	{
		return file instanceof GameViewFile;
	}

	@Override
	public @NotNull FileEditor createEditor(@NotNull Project project, @NotNull VirtualFile file)
	{
		return new GameViewEditor(file, GameViewService.of(project).panel());
	}

	@Override
	public @NotNull String getEditorTypeId()
	{
		return "testkit-game-view";
	}

	@Override
	public @NotNull FileEditorPolicy getPolicy()
	{
		return FileEditorPolicy.HIDE_DEFAULT_EDITOR;
	}

	private static final class GameViewEditor extends UserDataHolderBase implements FileEditor
	{

		private final VirtualFile file;
		private final GameViewPanel panel;
		private final JPanel holder = new JPanel(new BorderLayout());

		private GameViewEditor(VirtualFile file, GameViewPanel panel)
		{
			this.file = file;
			this.panel = panel;
			holder.add(panel, BorderLayout.CENTER);
		}

		@Override
		public @NotNull JComponent getComponent()
		{
			return holder;
		}

		@Override
		public JComponent getPreferredFocusedComponent()
		{
			return panel;
		}

		@Override
		public @NotNull String getName()
		{
			return "Minecraft";
		}

		@Override
		public @NotNull VirtualFile getFile()
		{
			return file;
		}

		@Override
		public void setState(@NotNull FileEditorState state)
		{
			// Nothing to restore.
		}

		@Override
		public boolean isModified()
		{
			return false;
		}

		@Override
		public boolean isValid()
		{
			return true;
		}

		@Override
		public void addPropertyChangeListener(@NotNull PropertyChangeListener listener)
		{
			// No properties change.
		}

		@Override
		public void removePropertyChangeListener(@NotNull PropertyChangeListener listener)
		{
			// No properties change.
		}

		@Override
		public void dispose()
		{
			// The panel outlives the tab; only let go of it.
			holder.removeAll();
		}
	}
}
