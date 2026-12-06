@ApplicationModule(
        allowedDependencies = {"common::exception", "common::security", "common::storage", "gym", "user", "crew"}
)
package com.limbing.limbing.record;

import org.springframework.modulith.ApplicationModule;