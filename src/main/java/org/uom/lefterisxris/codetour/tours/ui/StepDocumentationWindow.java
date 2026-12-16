package org.uom.lefterisxris.codetour.tours.ui;

import com.intellij.codeInsight.documentation.DocumentationComponent;
import com.intellij.codeInsight.documentation.DocumentationManager;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.intellij.ui.components.JBScrollPane;
import org.jetbrains.annotations.NotNull;
import org.uom.lefterisxris.codetour.tours.domain.Step;
import org.uom.lefterisxris.codetour.tours.state.StateManager;
import org.uom.lefterisxris.codetour.tours.state.StepSelectionNotifier;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;

import static org.uom.lefterisxris.codetour.tours.service.Utils.renderFullDoc;

/** Dockable documentation panel for the currently selected tour step. */
public class StepDocumentationWindow extends JPanel {
   public static final String ID = "Tour Documentation";

   private final Project project;
   private final JPanel documentHost = new JPanel(new BorderLayout());
   private final JButton previousButton = new JButton(AllIcons.Actions.Back);
   private final JButton nextButton = new JButton(AllIcons.Actions.Forward);

   public StepDocumentationWindow(@NotNull Project project) {
      super(new BorderLayout());
      this.project = project;

      previousButton.setToolTipText("Navigate to the Previous Step (Ctrl+Alt+Q)");
      nextButton.setToolTipText("Navigate to the Next Step (Ctrl+Alt+W)");
      previousButton.addActionListener(event -> StateManager.getPrevStep().ifPresent(step ->
            project.getMessageBus().syncPublisher(StepSelectionNotifier.TOPIC).selectStep(step)));
      nextButton.addActionListener(event -> StateManager.getNextStep().ifPresent(step ->
            project.getMessageBus().syncPublisher(StepSelectionNotifier.TOPIC).selectStep(step)));

      JPanel navigation = new JPanel();
      navigation.add(previousButton);
      navigation.add(nextButton);
      add(new JBScrollPane(documentHost), BorderLayout.CENTER);
      add(navigation, BorderLayout.SOUTH);
   }

   public static void showStep(Step step, Project project, boolean navigationButtons) {
      ToolWindow toolWindow = ToolWindowManager.getInstance(project).getToolWindow(ID);
      if (toolWindow == null) return;

      toolWindow.show(() -> Arrays.stream(toolWindow.getContentManager().getContents())
            .map(content -> content.getComponent())
            .filter(StepDocumentationWindow.class::isInstance)
            .map(StepDocumentationWindow.class::cast)
            .findFirst()
            .ifPresent(window -> window.displayStep(step, navigationButtons)));
   }

   private void displayStep(Step step, boolean navigationButtons) {
      String stepDoc = renderFullDoc(
            StateManager.getStepMetaLabel(step.getTitle()).orElse("Step " + step.getTitle()),
            step.getDescription(),
            step.getFile() != null ? String.format("%s:%s", step.getFile(), step.getLine()) : "");

      DocumentationManager manager = DocumentationManager.getInstance(project);
      DocumentationComponent documentation = new DocumentationComponent(manager);
      documentation.setData(null, stepDoc, null, null, null);
      documentHost.removeAll();
      documentHost.add(documentation, BorderLayout.CENTER);
      previousButton.setVisible(navigationButtons);
      nextButton.setVisible(navigationButtons);
      previousButton.setEnabled(navigationButtons && StateManager.hasPrevStep());
      nextButton.setEnabled(navigationButtons && StateManager.hasNextStep());
      documentHost.revalidate();
      documentHost.repaint();
   }
}
