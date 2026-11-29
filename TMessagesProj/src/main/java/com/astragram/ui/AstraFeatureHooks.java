package com.astragram.ui;

import com.astragram.android.AstraRuntime;
import com.astragram.core.feature.AstraFeature;

/** Side effects for feature toggles that upstream code observes. */
public final class AstraFeatureHooks {

    private AstraFeatureHooks() {
    }

    public static void onToggle(AstraFeature feature, boolean enabled) {
        AstraRuntime.onFeatureToggled(feature, enabled);
    }
}
