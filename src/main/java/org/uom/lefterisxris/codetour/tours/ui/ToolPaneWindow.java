package org.uom.lefterisxris.codetour.tours.ui;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.fileEditor.OpenFileDescriptor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.JBPopupMenu;
import com.intellij.openapi.ui.MessageDialogBuilder;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.JBColor;
import com.intellij.ui.treeStructure.Tree;
import com.intellij.util.ui.JBUI;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.uom.lefterisxris.codetour.tours.domain.OnboardingAssistant;
import org.uom.lefterisxris.codetour.tours.domain.Props;
import org.uom.lefterisxris.codetour.tours.domain.Step;
import org.uom.lefterisxris.codetour.tours.domain.Tour;
import org.uom.lefterisxris.codetour.tours.service.AppSettingsState;
import org.uom.lefterisxris.codetour.tours.service.Navigator;
import org.uom.lefterisxris.codetour.tours.service.ProjectTourSettingsState;
import org.uom.lefterisxris.codetour.tours.service.TourValidator;
import org.uom.lefterisxris.codetour.tours.service.Utils;
import org.uom.lefterisxris.codetour.tours.state.StateManager;
import org.uom.lefterisxris.codetour.tours.state.StepSelectionNotifier;
import org.uom.lefterisxris.codetour.tours.state.TourSettingsNotifier;
import org.uom.lefterisxris.codetour.tours.state.TourUpdateNotifier;

import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreePath;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDateTime;
import java.util.List;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Code Tour - Tool Window (Tours Navigation and Management).
 * Contains the editable tree representation of all the available Tours and provides
 * easy single-click navigation on Steps and Prev/Next buttons
 *
 * @author Eleftherios Chrysochoidis
 * Date: 11/4/2022
 */
public class ToolPaneWindow {

   private static final String ID = "Tours Navigation";
   private static final Logger LOG = Logger.getInstance(ToolPaneWindow.class);
   private static final String TREE_TITLE = "Code Tours";

   private final JPanel panel;
   private Tree toursTree;

   private final ToolWindow toolWindow;
   private final Project project;
   private final StateManager stateManager;

   public ToolPaneWindow(@NotNull Project project, @NotNull ToolWindow toolWindow) {

      this.toolWindow = toolWindow;
      this.project = project;
      this.stateManager = new StateManager(project);
      panel = new JPanel(new BorderLayout());

      createToursTee(project);

      createNavigationButtons();

      registerMessageBusListener();
   }

   public JPanel getContent() {
      return panel;
   }

   /**
    * Handle plugin messaging
    */
   public void registerMessageBusListener() {
      project.getMessageBus().connect().subscribe(TourUpdateNotifier.TOPIC, (TourUpdateNotifier)(tour) -> {
         stateManager.reloadState();
         createToursTee(project);
         selectTourLastStep(tour);
      });
      project.getMessageBus().connect().subscribe(TourSettingsNotifier.TOPIC,
            (TourSettingsNotifier)this::reloadToursState);

      project.getMessageBus().connect().subscribe(StepSelectionNotifier.TOPIC, (StepSelectionNotifier)(step) -> {
         StateManager.getActiveTour().ifPresent(tour -> {
            if (!toolWindow.isVisible())
               toolWindow.show();
            selectTourStep(tour, StateManager.getActiveStepIndex());
         });
      });
   }

   private void createToursTee(Project project) {

      final List<Tour> tours = stateManager.getTours();

      final DefaultMutableTreeNode root = new DefaultMutableTreeNode(TREE_TITLE);

      final String activeId = StateManager.getActiveTour().map(tour -> tour.getId()).orElse("Null");
      if (ProjectTourSettingsState.getInstance(project).isGroupByDirectory()) {
         DirectoryGroup groups = new DirectoryGroup();
         for (Tour tour : tours) {
            DirectoryGroup group = groups;
            String path = tour.getSourcePath();
            if (path != null && path.contains("/")) {
               for (String part : path.substring(0, path.lastIndexOf('/')).split("/")) {
                  group = group.directories.computeIfAbsent(part, ignored -> new DirectoryGroup());
               }
            }
            group.tours.add(tour);
         }
         addDirectoryGroup(root, groups);
      } else {
         tours.forEach(tour -> addTourNode(root, tour));
      }
      toursTree = new Tree(root);

      // Set custom renderer to have control of formatting (e.g. icons, size etc)
      toursTree.setCellRenderer(new TreeRenderer(activeId));
      if (ProjectTourSettingsState.getInstance(project).isGroupByDirectory()) {
         expandDirectories(root);
      }

      // Handle click events
      toursTree.addMouseListener(new MouseAdapter() {
         @Override
         public void mouseReleased(MouseEvent e) {
            if (e.getButton() != MouseEvent.BUTTON1 && e.getButton() != MouseEvent.BUTTON3) return;
            final TreePath pathSelected = toursTree.getClosestPathForLocation(e.getX(), e.getY());
            if (pathSelected == null) return;
            final Rectangle bounds = toursTree.getPathBounds(pathSelected);
            // Accept the space to the right of a row's label, while ignoring indentation and empty space below the tree.
            if (bounds == null || e.getX() < bounds.x || e.getY() < bounds.y || e.getY() >= bounds.y + bounds.height) return;
            toursTree.setSelectionPath(pathSelected);

            if (!(pathSelected.getLastPathComponent() instanceof DefaultMutableTreeNode)) return;
            final DefaultMutableTreeNode node = (DefaultMutableTreeNode)pathSelected.getLastPathComponent();
            if (node.getUserObject() instanceof String && TREE_TITLE.equals(node.getUserObject().toString())) {
               rootClickListener(e);
               return;
            }
            if (node.getUserObject() instanceof Tour) {
               tourClickListener(e, node);
               return;
            }
            if (node.getUserObject() instanceof Step) {
               stepClickListener(e, node, project);
            }
         }
      });

      final JPanel treePanel = new JPanel(new BorderLayout());
      treePanel.setName("treePanel");
      final JBScrollPane scrollPane = new JBScrollPane(toursTree);
      treePanel.add(scrollPane, BorderLayout.CENTER);
      for (int i = 0; i < panel.getComponentCount(); i++) {
         if ("treePanel".equals(panel.getComponent(i).getName())) {
            panel.remove(i);
            break;
         }
      }
      panel.add(treePanel, BorderLayout.CENTER);
   }

   private static class DirectoryGroup {
      final Map<String, DirectoryGroup> directories = new TreeMap<>();
      final List<Tour> tours = new ArrayList<>();
   }

   private void addDirectoryGroup(DefaultMutableTreeNode parent, DirectoryGroup group) {
      group.directories.forEach((name, children) -> {
         DefaultMutableTreeNode directory = new DefaultMutableTreeNode(name);
         parent.add(directory);
         addDirectoryGroup(directory, children);
      });
      group.tours.forEach(tour -> addTourNode(parent, tour));
   }

   private void addTourNode(DefaultMutableTreeNode parent, Tour tour) {
      DefaultMutableTreeNode node = new DefaultMutableTreeNode(tour);
      tour.getSteps().forEach(step -> node.add(new DefaultMutableTreeNode(step)));
      parent.add(node);
   }

   private void expandDirectories(DefaultMutableTreeNode node) {
      toursTree.expandPath(new TreePath(node.getPath()));
      for (int i = 0; i < node.getChildCount(); i++) {
         DefaultMutableTreeNode child = (DefaultMutableTreeNode)node.getChildAt(i);
         if (child.getUserObject() instanceof String) expandDirectories(child);
      }
   }

   private void createNavigationButtons() {
      final JButton previousButton = new JButton("Previous Step");
      previousButton.setToolTipText("Navigate to the Previous Step of the active Tour (Ctrl+Alt+Q)");
      previousButton.addActionListener(e -> {
         LOG.info("Previous button pressed!");

         // Navigate to the previous Step if exist
         StateManager.getActiveTour().ifPresent(tour -> {
            StateManager.getPrevStep().ifPresent(step -> selectTourStep(tour, StateManager.getActiveStepIndex()));
         });

      });

      final JButton nextButton = new JButton("Next Step");
      nextButton.setToolTipText("Navigate to the Next Step of the active Tour (Ctrl+Alt+W)");
      nextButton.addActionListener(e -> {
         LOG.info("Next button pressed!");

         // Navigate to the next Step if exist
         StateManager.getActiveTour().ifPresent(tour -> {
            StateManager.getNextStep().ifPresent(step -> selectTourStep(tour, StateManager.getActiveStepIndex()));
         });
      });

      final JButton reloadButton = new JButton("Reload");
      reloadButton.setToolTipText("Reload the tours from the related files");
      reloadButton.addActionListener(e -> {
         LOG.info("Re-creating the tree");
         reloadToursState();
      });

      boolean grouped = ProjectTourSettingsState.getInstance(project).isGroupByDirectory();
      JToggleButton flatView = new ViewModeButton(AllIcons.Actions.ListFiles, "Flat list", !grouped);
      JToggleButton directoryView = new ViewModeButton(AllIcons.Actions.ShowAsTree, "Directory tree", grouped);
      ButtonGroup viewModes = new ButtonGroup();
      viewModes.add(flatView);
      viewModes.add(directoryView);
      flatView.addActionListener(event -> setDirectoryView(false));
      directoryView.addActionListener(event -> setDirectoryView(true));
      JPanel viewPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
      viewPanel.setBorder(JBUI.Borders.empty(3, 4));
      viewPanel.add(flatView);
      viewPanel.add(directoryView);
      panel.add(viewPanel, BorderLayout.NORTH);

      final JPanel buttonsPanel = new JPanel();
      buttonsPanel.add(previousButton);
      buttonsPanel.add(nextButton);
      buttonsPanel.add(reloadButton);
      panel.add(buttonsPanel, BorderLayout.SOUTH);
   }

   /** Keeps the selected state visible even when the tool window loses focus. */
   private static final class ViewModeButton extends JToggleButton {
      private static final Color SELECTED_BACKGROUND = new JBColor(0xD6E8FF, 0x254D78);
      private static final Color SELECTED_BORDER = new JBColor(0x3574F0, 0x548AF7);
      private static final Color HOVER_BACKGROUND = new JBColor(0xE8E8E8, 0x393B40);

      ViewModeButton(Icon icon, String name, boolean selected) {
         super(icon, selected);
         setToolTipText(name);
         getAccessibleContext().setAccessibleName(name);
         setOpaque(false);
         setContentAreaFilled(false);
         setBorderPainted(false);
         setPreferredSize(JBUI.size(26, 24));
      }

      @Override
      protected void paintComponent(Graphics graphics) {
         Graphics2D g = (Graphics2D)graphics.create();
         try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int arc = JBUI.scale(5);
            if (isSelected() || getModel().isRollover()) {
               g.setColor(isSelected() ? SELECTED_BACKGROUND : HOVER_BACKGROUND);
               g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
            }
            if (isSelected() || hasFocus()) {
               g.setColor(SELECTED_BORDER);
               g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
            }
            Icon icon = getIcon();
            icon.paintIcon(this, g, (getWidth() - icon.getIconWidth()) / 2, (getHeight() - icon.getIconHeight()) / 2);
         } finally {
            g.dispose();
         }
      }
   }

   private void setDirectoryView(boolean grouped) {
      ProjectTourSettingsState settings = ProjectTourSettingsState.getInstance(project);
      if (settings.isGroupByDirectory() == grouped) return;
      settings.setGroupByDirectory(grouped);
      createToursTee(project);
      StateManager.getActiveTour().ifPresent(tour -> selectTourStep(tour, StateManager.getActiveStepIndex(), false));
   }

   //region Tree Nodes listeners
   private void rootClickListener(MouseEvent e) {
      // Create new Tour option
      if (e.getButton() == MouseEvent.BUTTON3) {
         final JBPopupMenu menu = new JBPopupMenu("Tour Context Menu");

         // Create new Tour
         final JMenuItem newTourAction = new JMenuItem("Create New Tour", AllIcons.Actions.AddFile);
         newTourAction.addActionListener(d -> createNewTourListener());

         // Enable/Disable Virtual Onboarding Assistant
         final String title = String.format("%s Virtual Onboarding Assistant",
               AppSettingsState.getInstance().isOnboardingAssistantOn() ? "Disable" : "Enable");
         final Icon icon = AppSettingsState.getInstance().isOnboardingAssistantOn()
               ? AllIcons.Actions.IntentionBulbGrey
               : AllIcons.Actions.IntentionBulb;
         final JMenuItem toggleOnboardTourAction = new JMenuItem(title, icon);
         toggleOnboardTourAction.addActionListener(d -> {
            AppSettingsState.getInstance().toggleOnboardingAssistant();
            reloadToursState();
         });

         Arrays.asList(newTourAction, toggleOnboardTourAction).forEach(menu::add);
         menu.show(toursTree, e.getX(), e.getY());
      }
   }

   private void tourClickListener(MouseEvent e, DefaultMutableTreeNode node) {
      final Tour tour = (Tour)node.getUserObject();
      // On Tour right click, show a context menu (Delete, Edit)
      if (e.getButton() == MouseEvent.BUTTON3) {
         final JBPopupMenu menu = new JBPopupMenu("Tour Context Menu");

         // Add new Step
         final JMenuItem newStepAction = new JMenuItem("Add new Step", AllIcons.Actions.AddFile);
         newStepAction.addActionListener(d -> addNewStepOnTourListener(tour));

         // Edit Action
         final JMenuItem editAction = new JMenuItem("Edit Tour", AllIcons.Actions.Edit);
         editAction.addActionListener(d -> editTourListener(tour));

         // Jump to Source Action
         final JMenuItem jumpToSourceAction = new JMenuItem("Jump to .tour Source", AllIcons.Actions.EditSource);
         jumpToSourceAction.addActionListener(d -> jumpToSourceTourListener(tour));

         // Delete Action
         final JMenuItem deleteAction = new JMenuItem("Delete Tour", AllIcons.Actions.DeleteTag);
         deleteAction.addActionListener(d -> deleteTourListener(tour));

         if (tour.getTitle().equals(OnboardingAssistant.ONBOARD_ASSISTANT_TITLE)) {
            // Disable Onboarding Assistant Action
            final JMenuItem disableOnboardAssistantAction = new JMenuItem("Disable Onboarding Assistant",
                  AllIcons.Actions.IntentionBulbGrey);
            disableOnboardAssistantAction.addActionListener(d -> {
               AppSettingsState.getInstance().setOnboardingAssistant(false);
               reloadToursState();
            });
            menu.add(disableOnboardAssistantAction);

            Arrays.asList(newStepAction, editAction, jumpToSourceAction, deleteAction)
                  .forEach(item -> item.setEnabled(false));
         }

         Arrays.asList(newStepAction, editAction, jumpToSourceAction, deleteAction).forEach(menu::add);
         menu.show(toursTree, e.getX(), e.getY());
      }
   }

   private void stepClickListener(MouseEvent e, DefaultMutableTreeNode node, Project project) {
      final Step step = (Step)node.getUserObject();
      final DefaultMutableTreeNode parentNode = (DefaultMutableTreeNode)node.getParent();
      final Tour tour = (Tour)parentNode.getUserObject();
      updateActiveTour(tour);

      // On Tour right click, show a context menu (Delete, Edit)
      if (e.getButton() == MouseEvent.BUTTON3) {
         final JBPopupMenu menu = new JBPopupMenu("Tour Context Menu");

         // Edit Step Action
         final JMenuItem editDescriptionAction = new JMenuItem("Edit Step", AllIcons.Actions.EditScheme);
         editDescriptionAction.addActionListener(d -> editStepListener(step, tour));

         // Move up Step
         final JMenuItem moveUpAction = new JMenuItem("Move Up", AllIcons.Actions.MoveUp);
         moveUpAction.addActionListener(d -> moveListener(step, tour, true));
         moveUpAction.setEnabled(node.getPreviousSibling() != null);

         // Move down Step
         final JMenuItem moveDownAction = new JMenuItem("Move Down", AllIcons.Actions.MoveDown);
         moveDownAction.addActionListener(d -> moveListener(step, tour, false));
         moveDownAction.setEnabled(node.getNextSibling() != null);

         // Delete Action
         final JMenuItem deleteAction = new JMenuItem("Delete Step", AllIcons.Actions.DeleteTag);
         deleteAction.addActionListener(d -> deleteStepListener(step, tour));

         if (tour.getTitle().equals(OnboardingAssistant.ONBOARD_ASSISTANT_TITLE)) {
            Arrays.asList(editDescriptionAction, moveUpAction, moveDownAction, deleteAction)
                  .forEach(item -> item.setEnabled(false));
         }

         Arrays.asList(editDescriptionAction, moveUpAction, moveDownAction, deleteAction)
               .forEach(menu::add);
         menu.show(toursTree, e.getX(), e.getY());
         return;
      }

      final int index = parentNode.getIndex(node);
      if (index >= 0)
         StateManager.setActiveStepIndex(index);
      Navigator.navigate(step, project);
   }
   //endregion

   private void createNewTourListener() {
      final Tour newTour = Tour.builder()
            .id(UUID.randomUUID().toString())
            .touFile("newTour" + Props.TOUR_EXTENSION_FULL)
            .title("A New Tour")
            .description("A New Tour")
            .createdAt(LocalDateTime.now())
            .steps(new ArrayList<>())
            .build();

      // Interactive creation (Title and filename) making sure that they are unique
      final Set<String> tourTitles = stateManager.getTours().stream()
            .map(Tour::getTitle)
            .collect(Collectors.toSet());
      final String updatedTitle = Messages.showInputDialog(project,
            "Input the title of the new Tour (should be unique)",
            "New Tour", AllIcons.Actions.NewFolder, newTour.getTitle(),
            new TourValidator(title -> StringUtils.isNotEmpty(title) && !tourTitles.contains(title)));
      if (updatedTitle == null) return; // i.e. hit cancel
      newTour.setTitle(updatedTitle);


      // Just make sure that the new file is unique
      final Set<String> tourFiles = stateManager.getTours().stream()
            .map(Tour::getTourFile)
            .collect(Collectors.toSet());
      final String updatedFilename = Messages.showInputDialog(project,
            "Input the file name of the new Tour (should end with .tour and be unique)",
            "New Tour", AllIcons.Actions.NewFolder, Utils.fileNameFromTitle(newTour.getTitle()),
            new TourValidator(fileName -> StringUtils.isNotEmpty(fileName) &&
                  fileName.endsWith(Props.TOUR_EXTENSION_FULL) && !tourFiles.contains(fileName)));
      if (updatedFilename == null) return; // i.e. hit cancel
      newTour.setTourFile(updatedFilename);

      stateManager.createTour(newTour);
      createToursTee(project);
      CodeTourNotifier.notifyTourAction(project, newTour, "Creation",
            String.format("Tour '%s' (file %s) has been created", newTour.getTitle(), newTour.getTourFile()));
   }

   //region Tour Context menu actions
   private void addNewStepOnTourListener(Tour tour) {
      MessageDialogBuilder.yesNo("", "");
      final boolean createDescriptionOnlyStep =
            MessageDialogBuilder.yesNo("Step Creation - Create a Description-Only Step?",
                        "To create a new Tour Step with navigation, go to the file you want to add a Step, " +
                              "<kbd>Right Click on the Editor's Gutter</kbd> (i.e. next to line numbers) > <kbd>Add Tour Step</kbd>" +
                              "\nHowever, you can create a Description-only Step (without navigation) from this option." +
                              "\nDo you want to create a Description-Only Step?")
                  .ask(project);

      if (createDescriptionOnlyStep) {
         final Step step = Step.builder()
               .title("A Description-Only Step")
               .description("# Simple Description\nI won't navigate you anywhere")
               .build();

         // Provide a dialog for Step editing
         final StepEditor stepEditor = new StepEditor(project, step);
         final boolean okSelected = stepEditor.showAndGet();
         if (!okSelected) return; // i.e. cancel the step creation

         final Step updatedStep = stepEditor.getUpdatedStep();
         tour.getSteps().add(updatedStep);
         stateManager.updateTour(tour);

         // Notify UI to re-render
         project.getMessageBus().syncPublisher(TourUpdateNotifier.TOPIC).tourUpdated(tour);
      }
   }

   private void editTourListener(Tour tour) {

      final String updatedTitle = Messages.showInputDialog(project, "Edit Tour's title",
            "Edit Tour", AllIcons.Actions.Edit, tour.getTitle(), null);
      if (updatedTitle == null || updatedTitle.equals(tour.getTitle())) return;

      tour.setTitle(updatedTitle);
      stateManager.updateTour(tour);

      LOG.info("Active Tour: " + tour.getTitle());
      createToursTee(project);
      updateActiveTour(tour);
      CodeTourNotifier.notifyTourAction(project, tour, "Tour Update",
            String.format("Tour's '%s' Title has been updated", tour.getTitle()));

      // Expand and select the first Step of the active Tour on the tree
      selectTourStep(tour, tour.getSteps().isEmpty() ? Optional.empty() : Optional.of(0), false);
   }

   private void jumpToSourceTourListener(Tour tour) {
      stateManager.findTourFile(tour).ifPresentOrElse(
            file -> new OpenFileDescriptor(project, file, 0).navigate(true),
            () -> CodeTourNotifier.error(project, String.format("Could not locate the source for Tour '%s'", tour.getTitle())));
   }

   private void deleteTourListener(Tour tour) {
      stateManager.deleteTour(tour);
      createToursTee(project);
      CodeTourNotifier.notifyTourAction(project, tour, "Deletion", String.format("Tour " +
            "'%s' (file %s) has been deleted", tour.getTitle(), tour.getTourFile()));
   }
   //endregion

   //region Step Context menu actions
   private void editStepListener(Step step, Tour tour) {
      final int index = tour.getSteps().indexOf(step);

      // Prompt dialog for Step update
      final StepEditor stepEditor = new StepEditor(project, step);
      final boolean okSelected = stepEditor.showAndGet();
      if (!okSelected || !stepEditor.isDirty()) return;

      final Step updatedStep = stepEditor.getUpdatedStep();
      tour.getSteps().set(index, updatedStep);

      stateManager.updateTour(tour);
      createToursTee(project);
      CodeTourNotifier.notifyTourAction(project, tour, "Step Update",
            String.format("Step '%s' has been updated", step.getTitle()));

      // Expand and select the Step on the tree
      selectTourStep(tour, Optional.of(index), false);
   }

   private void moveListener(Step step, Tour tour, boolean up) {
      final int index = tour.getSteps().indexOf(step);
      final int newIndex = up ? index - 1 : index + 1;
      tour.getSteps().remove(index);
      if (tour.getSteps().size() <= newIndex || newIndex < 0)
         CodeTourNotifier.error(project, String.format("Cannot move Step '%s' %s!",
               step.getTitle(), up ? "up" : "down"));

      tour.getSteps().add(newIndex, step);

      stateManager.updateTour(tour);
      createToursTee(project);
      CodeTourNotifier.notifyTourAction(project, tour, "Steps Order Update", "Steps have been re-arranged!");

      // Expand and select the last Step of the active Tour on the tree
      selectTourStep(tour, Optional.of(newIndex), false);
   }

   private void deleteStepListener(Step step, Tour tour) {
      final int index = tour.getSteps().indexOf(step);
      tour.getSteps().remove(index);
      stateManager.updateTour(tour);
      createToursTee(project);
      CodeTourNotifier.notifyTourAction(project, tour, "Step Deletion", String.format("Step " +
            "'%s' has been removed from Tour '%s'", step.getTitle(), tour.getTitle()));

      // Expand and select a Step on the tree (on the same index)
      selectTourStep(tour, Optional.of(Math.min(tour.getSteps().size() - 1, index)), false);
   }
   //endregion

   /**
    * Persist the selected tour and also notify the tree (for proper rendering)
    */
   private void updateActiveTour(Tour tour) {
      StateManager.setActiveTour(tour);
      if (toursTree != null && toursTree.getCellRenderer() instanceof TreeRenderer) {
         final TreeRenderer renderer = (TreeRenderer)toursTree.getCellRenderer();

         renderer.setSelectedTourId(tour != null ? tour.getId() : "");
      }
   }

   private void selectTourLastStep(Tour tour) {
      selectTourStep(tour, Optional.empty());
   }

   private void selectTourStep(Tour tour, Optional<Integer> activeStepIndex) {
      selectTourStep(tour, activeStepIndex, true);
   }

   private void selectTourStep(Tour tour, Optional<Integer> activeStepIndex, boolean navigate) {
      if (toursTree == null) return;
      DefaultMutableTreeNode root = (DefaultMutableTreeNode)toursTree.getModel().getRoot();
      Enumeration<?> nodes = root.depthFirstEnumeration();
      while (nodes.hasMoreElements()) {
         DefaultMutableTreeNode node = (DefaultMutableTreeNode)nodes.nextElement();
         if (!(node.getUserObject() instanceof Tour candidate) || !sameTour(candidate, tour)) continue;
         TreePath tourPath = new TreePath(node.getPath());
         toursTree.expandPath(tourPath);
         int index = activeStepIndex.orElse(node.getChildCount() - 1);
         if (index < 0 || index >= node.getChildCount()) {
            toursTree.setSelectionPath(tourPath);
            toursTree.scrollPathToVisible(tourPath);
            StateManager.setActiveStepIndex(null);
            return;
         }
         DefaultMutableTreeNode stepNode = (DefaultMutableTreeNode)node.getChildAt(index);
         TreePath stepPath = new TreePath(stepNode.getPath());
         toursTree.setSelectionPath(stepPath);
         toursTree.scrollPathToVisible(stepPath);
         StateManager.setActiveStepIndex(index);
         if (navigate && activeStepIndex.isPresent()) Navigator.navigate((Step)stepNode.getUserObject(), project);
         return;
      }
   }

   private boolean sameTour(Tour first, Tour second) {
      if (first == second) return true;
      if (first.getSourcePath() != null && second.getSourcePath() != null)
         return first.getSourcePath().equals(second.getSourcePath());
      if (first.getId() != null && second.getId() != null) return first.getId().equals(second.getId());
      return Objects.equals(first.getTitle(), second.getTitle());
   }

   private void reloadToursState() {
      stateManager.reloadState();
      updateActiveTour(null); // reset the activeTour
      createToursTee(project);
   }
}
