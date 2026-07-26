package com.rmagnocopilot.offgridintj.ui;

import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentFactory;
import org.jetbrains.annotations.NotNull;

public final class OffGridToolWindowFactory implements ToolWindowFactory, DumbAware {
    @Override
    public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow toolWindow) {
        OffGridPanel panel = new OffGridPanel(project);
        Content content = ContentFactory.getInstance().createContent(panel, "Chat local", false);
        toolWindow.getContentManager().addContent(content);
    }
}
