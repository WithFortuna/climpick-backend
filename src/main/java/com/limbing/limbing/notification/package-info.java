@ApplicationModule(
        allowedDependencies = {"common::exception", "common::security", "user", "record", "crew", "rank", "translation",
                "experiment"}
)
package com.limbing.limbing.notification;

import org.springframework.modulith.ApplicationModule;
