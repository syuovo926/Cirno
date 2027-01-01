package io.github.adkimsm.cirno.services;

import android.content.Context;
import android.os.Process;
import android.os.UserHandle;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import java.util.HashSet;
import java.util.Set;
import io.github.adkimsm.cirno.GlobalVars;
import io.github.adkimsm.cirno.reflect.CakeReflection;
import io.github.adkimsm.cirno.utils.PKGUtils;

public final class OfflineSleepRoles {
    private OfflineSleepRoles() {}

    public static Set<String> protectedPackages(Context context, int userId) {
        return protectedPackages(context, userId, true);
    }

    public static Set<String> knownProtectedPackages(Context context, int userId) {
        return protectedPackages(context, userId, false);
    }

    private static Set<String> protectedPackages(Context context, int userId, boolean allowOwnerFallback) {
        Context userContext = context;
        if (userId != PKGUtils.getUserId(Process.myUid())) {
            try {
                UserHandle user = UserHandle.getUserHandleForUid(userId * 100_000);
                userContext = (Context) CakeReflection.callMethod(context, "createContextAsUser", user, 0);
            } catch (Throwable ignored) {
                // The hook preserves its previous safety fallback; the UI must not label another user's defaults.
                if (!allowOwnerFallback) return Set.of(GlobalVars.PACKAGE_NAME);
            }
        }
        Set<String> result = new HashSet<>();
        result.add(GlobalVars.PACKAGE_NAME);
        try {
            String sms = Telephony.Sms.getDefaultSmsPackage(userContext);
            if (sms != null) result.add(sms);
        } catch (Throwable ignored) {}
        try {
            TelecomManager telecom = userContext.getSystemService(TelecomManager.class);
            String dialer = telecom == null ? null : telecom.getDefaultDialerPackage();
            if (dialer != null) result.add(dialer);
        } catch (Throwable ignored) {}
        return Set.copyOf(result);
    }
}
