package org.uom.lefterisxris.codetour.tours.service;

import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBTextField;
import com.intellij.util.ui.FormBuilder;
import org.jetbrains.annotations.Nls;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.uom.lefterisxris.codetour.tours.state.TourSettingsNotifier;

import javax.swing.*;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/** Project-level settings for the directory containing CodeTour files. */
public class ProjectTourSettingsConfigurable implements Configurable {

   private final Project project;
   private JBCheckBox onboardingAssistantCheckBox;
   private ComboBox<AppSettingsState.SortOptionE> sortOptionComboBox;
   private ComboBox<AppSettingsState.SortDirectionE> sortDirectionComboBox;
   private JBTextField tourDirectoryField;
   private JPanel panel;

   public ProjectTourSettingsConfigurable(@NotNull Project project) {
      this.project = project;
   }

   @Nls(capitalization = Nls.Capitalization.Title)
   @Override
   public String getDisplayName() {
      return "CodeTour";
   }

   @Nullable
   @Override
   public JComponent createComponent() {
      onboardingAssistantCheckBox = new JBCheckBox("Enable/disable virtual onboarding assistant");
      sortOptionComboBox = new ComboBox<>(AppSettingsState.SortOptionE.values());
      sortDirectionComboBox = new ComboBox<>(AppSettingsState.SortDirectionE.values());
      tourDirectoryField = new JBTextField();
      tourDirectoryField.getEmptyText().setText(".tours (default)");
      tourDirectoryField.setToolTipText("Project-relative directory for .tour files; leave blank to use .tours");
      panel = FormBuilder.createFormBuilder()
            .addComponent(onboardingAssistantCheckBox, 1)
            .addLabeledComponent(new JBLabel("Tours sort option:"), sortOptionComboBox, 2)
            .addLabeledComponent(new JBLabel("Sort direction: ascending / descending"), sortDirectionComboBox, 3)
            .addComponent(new JSeparator())
            .addLabeledComponent(new JBLabel("Tour directory (project-relative):"), tourDirectoryField)
            .addComponent(new JBLabel("Leave blank to use .tours in the project root."))
            .getPanel();
      return panel;
   }

   @Override
   public boolean isModified() {
      AppSettingsState appSettings = AppSettingsState.getInstance();
      return onboardingAssistantCheckBox.isSelected() != appSettings.isOnboardingAssistant()
            || sortOptionComboBox.getItem() != appSettings.getSortOption()
            || sortDirectionComboBox.getItem() != appSettings.getSortDirection()
            || !tourDirectoryField.getText().trim().equals(
                  ProjectTourSettingsState.getInstance(project).getCustomTourDirectory());
   }

   @Override
   public void apply() throws ConfigurationException {
      String value = tourDirectoryField.getText().trim();
      if (!isValidRelativeDirectory(value)) {
         throw new ConfigurationException(
               "Enter a valid project-relative path, such as docs/tours. Absolute paths and paths starting with .. are not allowed.");
      }
      AppSettingsState appSettings = AppSettingsState.getInstance();
      ProjectTourSettingsState settings = ProjectTourSettingsState.getInstance(project);
      boolean settingsChanged = onboardingAssistantCheckBox.isSelected() != appSettings.isOnboardingAssistant()
            || sortOptionComboBox.getItem() != appSettings.getSortOption()
            || sortDirectionComboBox.getItem() != appSettings.getSortDirection();
      boolean directoryChanged = !value.equals(settings.getCustomTourDirectory());

      appSettings.setOnboardingAssistant(onboardingAssistantCheckBox.isSelected());
      appSettings.setSortOption(sortOptionComboBox.getItem());
      appSettings.setSortDirection(sortDirectionComboBox.getItem());
      if (directoryChanged) settings.setCustomTourDirectory(value);
      if (settingsChanged || directoryChanged) {
         project.getMessageBus().syncPublisher(TourSettingsNotifier.TOPIC).settingsChanged();
      }
   }

   @Override
   public void reset() {
      AppSettingsState appSettings = AppSettingsState.getInstance();
      onboardingAssistantCheckBox.setSelected(appSettings.isOnboardingAssistant());
      sortOptionComboBox.setItem(appSettings.getSortOption());
      sortDirectionComboBox.setItem(appSettings.getSortDirection());
      tourDirectoryField.setText(ProjectTourSettingsState.getInstance(project).getCustomTourDirectory());
   }

   @Override
   public void disposeUIResources() {
      onboardingAssistantCheckBox = null;
      sortOptionComboBox = null;
      sortDirectionComboBox = null;
      tourDirectoryField = null;
      panel = null;
   }

   private static boolean isValidRelativeDirectory(String value) {
      if (value.isEmpty()) return true;
      try {
         Path path = Path.of(value).normalize();
         return !path.isAbsolute() && !path.startsWith("..");
      } catch (InvalidPathException e) {
         return false;
      }
   }
}
