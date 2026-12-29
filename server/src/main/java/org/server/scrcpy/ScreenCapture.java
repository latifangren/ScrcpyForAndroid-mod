package org.server.scrcpy;

import android.graphics.Rect;
import android.hardware.display.VirtualDisplay;
import android.os.Build;
import android.os.IBinder;
import android.view.Surface;

import org.server.scrcpy.wrappers.ServiceManager;
import org.server.scrcpy.wrappers.SurfaceControl;


public class ScreenCapture {

    private final Device device;
    private IBinder display;
    private VirtualDisplay virtualDisplay;

    public ScreenCapture(Device device) {
        this.device = device;
    }

    public void start(Surface surface) {
        Rect deviceRect = device.getScreenInfo().getDeviceSize().toRect();
        Rect videoRect = device.getScreenInfo().getVideoSize().toRect();
        int layerStack = device.getLayerStack();

        if (display != null) {
            SurfaceControl.destroyDisplay(display);
            display = null;
        }
        if (virtualDisplay != null) {
            virtualDisplay.release();
            virtualDisplay = null;
        }

        if (device.isNewDisplay()) {
            try {
                // Own-content virtual display (upstream --new-display):
                // PUBLIC | PRESENTATION | OWN_CONTENT_ONLY, plus
                // SUPPORTS_TOUCH (64), SHOULD_SHOW_SYSTEM_DECORATIONS (512)
                // and TRUSTED (1024). Without SUPPORTS_TOUCH the display
                // renders but injected touches are ignored (verified on a
                // folded Z Flip3: DOWN events logged, launcher unresponsive).
                int flags = 0x00000001 | 0x00000002 | 0x00000008 | 0x00000040 | 0x00000200 | 0x00000400;
                virtualDisplay = ServiceManager.getDisplayManager().createNewVirtualDisplay(
                        "scrcpy", deviceRect.width(), deviceRect.height(), device.getDensityDpi(), surface, flags);
                int newId = virtualDisplay.getDisplay().getDisplayId();
                device.setDisplayId(newId);
                Ln.i("Display: own-content VirtualDisplay id=" + newId + " "
                        + deviceRect.width() + "x" + deviceRect.height() + " dpi=" + device.getDensityDpi());
                launchHome(newId);
                return;
            } catch (Exception e) {
                Ln.e("Own-content VirtualDisplay failed", e);
                throw new AssertionError("Could not create new display");
            }
        }

        // Come scrcpy ufficiale: su Android 14+ createDisplay non esiste più.
        // Prima l'API nascosta DisplayManager.createVirtualDisplay(displayId),
        // poi SurfaceControl, infine AUTO_MIRROR.
        try {
            virtualDisplay = ServiceManager.getDisplayManager()
                    .createVirtualDisplay("scrcpy", videoRect.width(), videoRect.height(),
                            device.getDisplayId(), surface);
            Ln.i("Display: using DisplayManager API (mirror displayId=" + device.getDisplayId()
                    + " " + videoRect.width() + "x" + videoRect.height() + ")");
            return;
        } catch (Exception displayManagerException) {
            Ln.e("DisplayManager capture failed, trying SurfaceControl", displayManagerException);
            try {
                display = createDisplay();
                setDisplaySurface(display, surface, deviceRect, videoRect, layerStack);
                Ln.i("Display: using SurfaceControl API (layerStack=" + layerStack + ")");
                return;
            } catch (Exception surfaceControlException) {
                Ln.e("SurfaceControl capture failed, trying AUTO_MIRROR VirtualDisplay", surfaceControlException);
                try {
                    virtualDisplay = ServiceManager.getDisplayManager()
                            .createMirrorVirtualDisplay("scrcpy", videoRect.width(), videoRect.height(),
                                    device.getDensityDpi(), surface);
                    Ln.i("Display: using AUTO_MIRROR VirtualDisplay dpi=" + device.getDensityDpi());
                } catch (Exception mirrorException) {
                    Ln.e("AUTO_MIRROR failed", mirrorException);
                    throw new AssertionError("Could not create display");
                }
            }
        }
    }

    private static void launchHome(int displayId) {
        try {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_MAIN);
            intent.addCategory(android.content.Intent.CATEGORY_HOME);
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            android.os.Bundle options = android.app.ActivityOptions.makeBasic()
                    .setLaunchDisplayId(displayId).toBundle();
            int result = ServiceManager.getActivityManager().startActivity(intent, options);
            Ln.i("Launched HOME on display " + displayId + " result=" + result);
        } catch (Exception e) {
            Ln.e("Could not launch HOME on new display", e);
        }
    }

    public void release() {
        device.setRotationListener(null);
        if (display != null) {
            SurfaceControl.destroyDisplay(display);
            display = null;
        }
        if (virtualDisplay != null) {
            virtualDisplay.release();
            virtualDisplay = null;
        }
    }

    private static IBinder createDisplay() throws Exception {
        // Since Android 12 (preview), secure displays could not be created with shell permissions anymore.
        // On Android 12 preview, SDK_INT is still R (not S), but CODENAME is "S".
        boolean secure = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || (Build.VERSION.SDK_INT == Build.VERSION_CODES.R && !"S".equals(
                Build.VERSION.CODENAME));
        return SurfaceControl.createDisplay("scrcpy", secure);
    }

    private static void setDisplaySurface(IBinder display, Surface surface, Rect deviceRect, Rect displayRect, int layerStack) {
        SurfaceControl.openTransaction();
        try {
            SurfaceControl.setDisplaySurface(display, surface);
            SurfaceControl.setDisplayProjection(display, 0, deviceRect, displayRect);
            SurfaceControl.setDisplayLayerStack(display, layerStack);
        } finally {
            SurfaceControl.closeTransaction();
        }
    }
}
