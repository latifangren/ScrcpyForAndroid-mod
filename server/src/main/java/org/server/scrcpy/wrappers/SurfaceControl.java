package org.server.scrcpy.wrappers;

import android.annotation.SuppressLint;
import android.graphics.Rect;
import android.os.IBinder;
import android.view.Surface;

import org.server.scrcpy.Ln;

@SuppressLint("PrivateApi")
public final class SurfaceControl {

    private static final Class<?> CLASS;

    static {
        try {
            CLASS = Class.forName("android.view.SurfaceControl");
        } catch (ClassNotFoundException e) {
            throw new AssertionError(e);
        }
    }

    private SurfaceControl() {
        // only static methods
    }

    public static void openTransaction() {
        try {
            CLASS.getMethod("openTransaction").invoke(null);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    public static void closeTransaction() {
        try {
            CLASS.getMethod("closeTransaction").invoke(null);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    public static void setDisplayProjection(IBinder displayToken, int orientation, Rect layerStackRect, Rect displayRect) {
        try {
            CLASS.getMethod("setDisplayProjection", IBinder.class, int.class, Rect.class, Rect.class)
                    .invoke(null, displayToken, orientation, layerStackRect, displayRect);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    public static void setDisplayLayerStack(IBinder displayToken, int layerStack) {
        try {
            CLASS.getMethod("setDisplayLayerStack", IBinder.class, int.class).invoke(null, displayToken, layerStack);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    public static void setDisplaySurface(IBinder displayToken, Surface surface) {
        try {
            CLASS.getMethod("setDisplaySurface", IBinder.class, Surface.class).invoke(null, displayToken, surface);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    public static IBinder createDisplay(String name, boolean secure) throws Exception {
        return (IBinder) CLASS.getMethod("createDisplay", String.class, boolean.class).invoke(null, name, secure);
    }

    // POWER_MODE_OFF = 0, POWER_MODE_NORMAL = 2 (SurfaceControl constants).
    // Turns every built-in physical display off/on while mirroring keeps
    // running, the same mechanism upstream scrcpy uses for --turn-screen-off.
    public static boolean setPhysicalDisplayPowerMode(int mode) {
        try {
            java.lang.reflect.Method setPower = CLASS.getMethod("setDisplayPowerMode", IBinder.class, int.class);
            boolean any = false;
            try {
                // Android 12+: physical display ids + tokens
                long[] ids = (long[]) CLASS.getMethod("getPhysicalDisplayIds").invoke(null);
                java.lang.reflect.Method getToken = CLASS.getMethod("getPhysicalDisplayToken", long.class);
                for (long id : ids) {
                    IBinder token = (IBinder) getToken.invoke(null, id);
                    if (token != null) {
                        setPower.invoke(null, token, mode);
                        any = true;
                    }
                }
            } catch (NoSuchMethodException e) {
                // Older Android: built-in display token
                IBinder token = (IBinder) CLASS.getMethod("getBuiltInDisplay", int.class).invoke(null, 0);
                if (token != null) {
                    setPower.invoke(null, token, mode);
                    any = true;
                }
            }
            return any;
        } catch (Exception e) {
            Ln.e("setPhysicalDisplayPowerMode failed", e);
            return false;
        }
    }

    public static void destroyDisplay(IBinder displayToken) {
        try {
            CLASS.getMethod("destroyDisplay", IBinder.class).invoke(null, displayToken);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
