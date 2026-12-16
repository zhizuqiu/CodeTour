package org.uom.lefterisxris.codetour.tours.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentFactory;
import org.jetbrains.annotations.NotNull;

public class StepDocumentationWindowFactory implements ToolWindowFactory {
   @Override
   public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow toolWindow) {
      StepDocumentationWindow documentationWindow = new StepDocumentationWindow(project);
      Content content = ContentFactory.getInstance().createContent(documentationWindow, null, false);
      toolWindow.getContentManager().addContent(content);
   }
}
