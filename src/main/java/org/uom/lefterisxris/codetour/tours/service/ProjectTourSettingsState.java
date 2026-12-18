package org.uom.lefterisxris.codetour.tours.service;

import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.components.StoragePathMacros;
import com.intellij.openapi.project.Project;
import com.intellij.util.xmlb.XmlSerializerUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Stores project-specific CodeTour settings. */
@State(
      name = "org.uom.lefterisxris.codetour.tours.service.ProjectTourSettingsState",
      storages = @Storage(StoragePathMacros.WORKSPACE_FILE)
)
public class ProjectTourSettingsState implements PersistentStateComponent<ProjectTourSettingsState> {

   /** Empty means the default .tours directory in the project root. */
   private String customTourDirectory = "";
   private boolean groupByDirectory;

   public boolean isGroupByDirectory() {
      return groupByDirectory;
   }

   public void setGroupByDirectory(boolean groupByDirectory) {
      this.groupByDirectory = groupByDirectory;
   }

   public static ProjectTourSettingsState getInstance(@NotNull Project project) {
      return project.getService(ProjectTourSettingsState.class);
   }

   public String getCustomTourDirectory() {
      return customTourDirectory;
   }

   public void setCustomTourDirectory(String customTourDirectory) {
      this.customTourDirectory = customTourDirectory == null ? "" : customTourDirectory.trim();
   }

   @Nullable
   @Override
   public ProjectTourSettingsState getState() {
      return this;
   }

   @Override
   public void loadState(@NotNull ProjectTourSettingsState state) {
      XmlSerializerUtil.copyBean(state, this);
   }
}
