package org.server.scrcpy;

import org.server.scrcpy.device.Point;
import android.os.Build;
import android.os.RemoteException;
import android.view.IRotationWatcher;
import android.view.InputEvent;

import org.server.scrcpy.wrappers.ServiceManager;

public final class Device {

    private static final int DISPLAY_ID_DEFAULT = 0;

    // private final ServiceManager serviceManager = new ServiceManager();
    private ScreenInfo screenInfo;
    private RotationListener rotationListener;
    private int displayId = DISPLAY_ID_DEFAULT;
    private int layerStack;
    private int densityDpi = 160;
    private final boolean newDisplay;

    public Device(Options options) {
        displayId = options.getDisplayId();
        newDisplay = options.isNewDisplay();
        if (newDisplay) {
            // Own-content virtual display: geometry comes from the request,
            // the real displayId only exists after ScreenCapture creates it.
            displayId = -1;
            densityDpi = options.getNewDisplayDpi() > 0 ? options.getNewDisplayDpi() : 420;
            Size requested = new Size(options.getNewDisplayWidth(), options.getNewDisplayHeight());
            Size videoSize = requested.scaleTo(options.getMaxSize());
            // Create the virtual display at the encoded size, not the
            // requested size: SurfaceFlinger scaling a 1080x2640 display
            // into a 520x1280 encoder surface crops the content and shifts
            // touch targets at every non-native resolution limit. Density
            // scales with it so the layout (dp) stays identical.
            Size deviceSize = videoSize;
            if (videoSize.getWidth() != requested.getWidth()) {
                densityDpi = Math.max(72, densityDpi * videoSize.getWidth() / requested.getWidth());
            }
            Ln.i("New display requested device=" + deviceSize.getWidth() + "x" + deviceSize.getHeight()
                    + " video=" + videoSize.getWidth() + "x" + videoSize.getHeight() + " dpi=" + densityDpi);
            screenInfo = new ScreenInfo(deviceSize, videoSize, false);
        } else {
            screenInfo = computeScreenInfo(options.getMaxSize());
        }
        if (!newDisplay && displayId == DISPLAY_ID_DEFAULT) {
            registerRotationWatcher(new IRotationWatcher.Stub() {
                @Override
                public void onRotationChanged(int rotation) throws RemoteException {
                    synchronized (Device.this) {
                        screenInfo = screenInfo.withRotation(rotation);

                        // notify
                        if (rotationListener != null) {
                            rotationListener.onRotationChanged(rotation);
                        }
                    }
                }
            });
        }
    }

    public static String getDeviceName() {
        return Build.MODEL;
    }

    public int getDisplayId() {
        return displayId;
    }

    public boolean isNewDisplay() {
        return newDisplay;
    }

    public void setDisplayId(int displayId) {
        this.displayId = displayId;
    }

    public int getLayerStack() {
        return layerStack;
    }

    public int getDensityDpi() {
        return densityDpi;
    }

    public synchronized ScreenInfo getScreenInfo() {
        return screenInfo;
    }

    @SuppressWarnings("checkstyle:MagicNumber")
    private ScreenInfo computeScreenInfo(int maxSize) {
        // Compute the video size and the padding of the content inside this video.
        // Principle:
        // - scale down the great side of the screen to maxSize (if necessary);
        // - scale down the other side so that the aspect ratio is preserved;
        // - round this value to the nearest multiple of 8 (H.264 only accepts multiples of 8)
        DisplayInfo displayInfo;
        try {
            displayInfo = ServiceManager.getDisplayManager().getDisplayInfo(displayId);
        } catch (Exception e) {
            displayInfo = ServiceManager.getDisplayManager().getDisplayInfo();
        }
        displayId = displayInfo.getDisplayId();
        layerStack = displayInfo.getLayerStack();
        densityDpi = displayInfo.getDensityDpi();
        boolean rotated = (displayInfo.getRotation() & 1) != 0;
        Size deviceSize = displayInfo.getSize();
        Size videoSize = deviceSize.scaleTo(maxSize);
        Ln.i("Screen size device=" + deviceSize.getWidth() + "x" + deviceSize.getHeight()
                + " video=" + videoSize.getWidth() + "x" + videoSize.getHeight());
        return new ScreenInfo(deviceSize, videoSize, rotated);
    }

    public Point getPhysicalPoint(Position position) {
        @SuppressWarnings("checkstyle:HiddenField") // it hides the field on purpose, to read it with a lock
                ScreenInfo screenInfo = getScreenInfo(); // read with synchronization
        Size videoSize = screenInfo.getVideoSize();
        Size clientVideoSize = position.getScreenSize();
        if (!videoSize.equals(clientVideoSize)) {
            // The client sends a click relative to a video with wrong dimensions,
            // the device may have been rotated since the event was generated, so ignore the event
            return null;
        }
        Size deviceSize = screenInfo.getDeviceSize();
        Point point = position.getPoint();
        int scaledX = point.getX() * deviceSize.getWidth() / videoSize.getWidth();
        int scaledY = point.getY() * deviceSize.getHeight() / videoSize.getHeight();
        return new Point(scaledX, scaledY);
    }

    public boolean injectInputEvent(InputEvent inputEvent, int mode) {
        if (!org.server.scrcpy.wrappers.InputManager.setDisplayId(inputEvent, displayId)) {
            Ln.w("Could not set displayId=" + displayId + " on input event");
        }
        boolean ok = ServiceManager.getInputManager().injectInputEvent(inputEvent, mode);
        if (!ok) {
            Ln.w("injectInputEvent failed displayId=" + displayId);
        }
        return ok;
    }

    public boolean isScreenOn() {
        return ServiceManager.getPowerManager().isScreenOn();
    }

    public void registerRotationWatcher(IRotationWatcher rotationWatcher) {
        ServiceManager.getWindowManager().registerRotationWatcher(rotationWatcher);
    }

    public synchronized void setRotationListener(RotationListener rotationListener) {
        this.rotationListener = rotationListener;
    }

    public Point NewgetPhysicalPoint(Point point) {
        // Il client mappa già i tocchi in pixel del device remoto.
        return point;
    }


    public interface RotationListener {
        void onRotationChanged(int rotation);
    }

}
