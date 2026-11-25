
package com.ridvan.fitx;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;

public final class NetworkUtils {

    private NetworkUtils() {
    }

    public static ConnectivityManager getManager(
            Context context) {

        return (ConnectivityManager)
                context.getSystemService(
                        Context.CONNECTIVITY_SERVICE
                );
    }

    public static boolean hasInternet(Context context) {

        ConnectivityManager manager =
                getManager(context);

        if (manager == null) {
            return false;
        }

        if (Build.VERSION.SDK_INT
                < Build.VERSION_CODES.M) {

            return false;
        }

        try {

            Network network =
                    manager.getActiveNetwork();

            if (network == null) {
                return false;
            }

            NetworkCapabilities capabilities =
                    manager.getNetworkCapabilities(
                            network
                    );

            return capabilities != null

                    && capabilities.hasCapability(
                    NetworkCapabilities
                            .NET_CAPABILITY_INTERNET
            )

                    && capabilities.hasCapability(
                    NetworkCapabilities
                            .NET_CAPABILITY_VALIDATED
            );

        } catch (SecurityException exception) {

            return false;
        }
    }
}
