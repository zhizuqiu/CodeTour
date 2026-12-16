package org.uom.lefterisxris.codetour.tours.service;

import com.intellij.openapi.project.Project;
import org.uom.lefterisxris.codetour.tours.domain.Step;
import org.uom.lefterisxris.codetour.tours.ui.StepDocumentationWindow;

/** Displays the selected tour step in the dockable documentation tool window. */
public class StepRenderer {
   private final Step step;
   private final Project project;
   private final boolean navigationButtons;

   private StepRenderer(Step step, Project project, boolean navigationButtons) {
      this.step = step;
      this.project = project;
      this.navigationButtons = navigationButtons;
   }

   public static StepRenderer getInstance(Step step, Project project) {
      return getInstance(step, project, true);
   }

   public static StepRenderer getInstance(Step step, Project project, boolean navigationButtons) {
      return new StepRenderer(step, project, navigationButtons);
   }

   public void show() {
      StepDocumentationWindow.showStep(step, project, navigationButtons);
   }
}
