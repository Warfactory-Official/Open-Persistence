package com.norwood.openpersistence.platform;

import com.norwood.openpersistence.Openpersistence;
import com.norwood.openpersistence.platform.services.EstatePlatform;
import com.norwood.openpersistence.platform.services.IPlatformHelper;
import com.norwood.openpersistence.platform.services.LoadoutPlatform;
import com.norwood.openpersistence.platform.services.OwnerThread;

import java.util.ServiceLoader;

public final class Services {

    public static final IPlatformHelper PLATFORM = load(IPlatformHelper.class);
    public static final LoadoutPlatform LOADOUT = load(LoadoutPlatform.class);
    public static final EstatePlatform ESTATE = load(EstatePlatform.class);
    public static final OwnerThread OWNER_THREAD = load(OwnerThread.class);

    private Services() {
    }

    public static <T> T load(Class<T> clazz) {
        final T loadedService = ServiceLoader.load(clazz)
                .findFirst()
                .orElseThrow(() -> new NullPointerException("Failed to load service for " + clazz.getName()));
        Openpersistence.LOGGER.debug("Loaded {} for service {}", loadedService, clazz);
        return loadedService;
    }
}
