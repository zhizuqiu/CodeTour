package org.uom.lefterisxris.codetour.tours.state;

import com.intellij.util.messages.Topic;

public interface TourSettingsNotifier {
   Topic<TourSettingsNotifier> TOPIC = Topic.create("CodeTour settings changed", TourSettingsNotifier.class);

   void settingsChanged();
}
