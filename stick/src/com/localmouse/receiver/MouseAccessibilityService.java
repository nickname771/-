package com.localmouse.receiver;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

public class MouseAccessibilityService extends AccessibilityService {

    public static boolean isServiceRunning = false;
    public static boolean isListening = false;
    private static MouseAccessibilityService instance;

    private WindowManager wm;
    private CursorOverlayView cursorView;
    private WindowManager.LayoutParams cursorParams;
    private int screenW = 1280, screenH = 720;
    private int curX = 640, curY = 360;

    private DatagramSocket serverSocket;
    private Thread serverThread;
    private InetAddress authorizedPhoneIp = null;
    private boolean isAskingPermission = false;
    private Handler uiHandler = new Handler(Looper.getMainLooper());

    private boolean isDragging = false;
    private int dragStartX = 0, dragStartY = 0;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        isServiceRunning = true;
        isListening = true;

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;
        curX = screenW / 2;
        curY = screenH / 2;

        setupCursorOverlay();
        startUdpServer();
    }

    public static void toggleListening(Context ctx) {
        if (instance == null) return;
        isListening = !isListening;
        if (!isListening) {
            instance.authorizedPhoneIp = null;
            instance.hideCursor();
        } else {
            instance.startUdpServer();
        }
    }

    private void setupCursorOverlay() {
        cursorView = new CursorOverlayView(this);
        int type = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        // Для AccessibilityService используем TYPE_ACCESSIBILITY_OVERLAY — работает без лишних разрешений поверх всех окон!
        type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;

        int size = Math.round(28 * getResources().getDisplayMetrics().density);
        cursorParams = new WindowManager.LayoutParams(
                size, size, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        cursorParams.gravity = Gravity.TOP | Gravity.LEFT;
        cursorParams.x = curX;
        cursorParams.y = curY;

        wm.addView(cursorView, cursorParams);
        cursorView.setVisibility(View.GONE);
    }

    private void showCursor() {
        uiHandler.post(() -> {
            if (cursorView != null) cursorView.setVisibility(View.VISIBLE);
        });
    }

    private void hideCursor() {
        uiHandler.post(() -> {
            if (cursorView != null) cursorView.setVisibility(View.GONE);
        });
    }

    private void startUdpServer() {
        if (serverThread != null && serverThread.isAlive()) return;
        serverThread = new Thread(() -> {
            try {
                if (serverSocket == null || serverSocket.isClosed()) {
                    serverSocket = new DatagramSocket(9876);
                }
                byte[] buf = new byte[256];
                while (isServiceRunning) {
                    DatagramPacket packet = new DatagramPacket(buf, buf.length);
                    serverSocket.receive(packet);
                    if (!isListening) continue;

                    String msg = new String(packet.getData(), 0, packet.getLength(), "UTF-8").trim();
                    InetAddress sender = packet.getAddress();

                    if (msg.equals("KITOS_DISCOVER")) {
                        if (authorizedPhoneIp != null && authorizedPhoneIp.equals(sender)) {
                            sendReply(sender, packet.getPort(), "KITOS_OK:" + Build.MODEL);
                            showCursor();
                        } else if (!isAskingPermission) {
                            askUserPermission(sender, packet.getPort());
                        }
                        continue;
                    }

                    if (authorizedPhoneIp == null || !authorizedPhoneIp.equals(sender)) continue;

                    handleCommand(msg);
                }
            } catch (Exception ignored) {}
        });
        serverThread.start();
    }

    private void askUserPermission(InetAddress phoneIp, int port) {
        isAskingPermission = true;
        uiHandler.post(() -> {
            try {
                AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
                b.setTitle("Локальный тачпад");
                b.setMessage("Разрешить управление?");
                b.setCancelable(false);
                b.setPositiveButton("Да", (d, w) -> {
                    authorizedPhoneIp = phoneIp;
                    isAskingPermission = false;
                    showCursor();
                    new Thread(() -> sendReply(phoneIp, port, "KITOS_OK:" + Build.MODEL)).start();
                });
                b.setNegativeButton("Нет", (d, w) -> {
                    authorizedPhoneIp = null;
                    isAskingPermission = false;
                });
                AlertDialog dlg = b.create();
                if (dlg.getWindow() != null) {
                    dlg.getWindow().setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
                }
                dlg.show();
            } catch (Exception e) {
                isAskingPermission = false;
            }
        });
    }

    private void sendReply(InetAddress addr, int port, String text) {
        try {
            byte[] data = text.getBytes("UTF-8");
            DatagramPacket p = new DatagramPacket(data, data.length, addr, port);
            serverSocket.send(p);
        } catch (Exception ignored) {}
    }

    private void handleCommand(String cmd) {
        if (cmd.startsWith("MOVE:")) {
            String[] parts = cmd.split(":");
            if (parts.length == 3) {
                int dx = Integer.parseInt(parts[1]);
                int dy = Integer.parseInt(parts[2]);
                curX = Math.max(0, Math.min(screenW - 5, curX + dx));
                curY = Math.max(0, Math.min(screenH - 5, curY + dy));
                uiHandler.post(() -> {
                    if (cursorView != null && cursorView.getVisibility() == View.VISIBLE) {
                        cursorParams.x = curX;
                        cursorParams.y = curY;
                        wm.updateViewLayout(cursorView, cursorParams);
                    }
                });
            }
        } else if (cmd.equals("CLICK")) {
            performClickGesture(curX, curY);
        } else if (cmd.equals("BACK")) {
            performGlobalAction(GLOBAL_ACTION_BACK);
        } else if (cmd.equals("DRAG_START")) {
            isDragging = true;
            dragStartX = curX;
            dragStartY = curY;
        } else if (cmd.equals("DRAG_END")) {
            if (isDragging) {
                isDragging = false;
                performSwipeGesture(dragStartX, dragStartY, curX, curY, 350);
            }
        } else if (cmd.equals("SCROLL:UP")) {
            performSwipeGesture(curX, Math.max(100, curY - 150), curX, Math.min(screenH - 100, curY + 250), 250);
        } else if (cmd.equals("SCROLL:DOWN")) {
            performSwipeGesture(curX, Math.min(screenH - 100, curY + 250), curX, Math.max(100, curY - 150), 250);
        }
    }

    private void performClickGesture(int x, int y) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return;
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription.Builder gb = new GestureDescription.Builder();
        gb.addStroke(new GestureDescription.StrokeDescription(p, 0, 40));
        dispatchGesture(gb.build(), null, null);
    }

    private void performSwipeGesture(int x1, int y1, int x2, int y2, int duration) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return;
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        GestureDescription.Builder gb = new GestureDescription.Builder();
        gb.addStroke(new GestureDescription.StrokeDescription(p, 0, duration));
        dispatchGesture(gb.build(), null, null);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}

    @Override
    public void onDestroy() {
        super.onDestroy();
        isServiceRunning = false;
        isListening = false;
        try {
            if (serverSocket != null) serverSocket.close();
            if (cursorView != null) wm.removeView(cursorView);
        } catch (Exception ignored) {}
    }

    // Рисуем красивую стрелку системного курсора
    private static class CursorOverlayView extends View {
        private Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Path arrow = new Path();
      
        public CursorOverlayView(Context ctx) {
            super(ctx);
            fill.setColor(Color.WHITE);
            fill.setStyle(Paint.Style.FILL);
            stroke.setColor(Color.BLACK);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(3f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            arrow.reset();
            arrow.moveTo(2, 2);
            arrow.lineTo(2, h * 0.8f);
            arrow.lineTo(w * 0.28f, h * 0.6f);
            arrow.lineTo(w * 0.45f, h * 0.92f);
            arrow.lineTo(w * 0.56f, h * 0.86f);
            arrow.lineTo(w * 0.39f, h * 0.54f);
            arrow.lineTo(w * 0.68f, h * 0.54f);
            arrow.close();
            canvas.drawPath(arrow, fill);
            canvas.drawPath(arrow, stroke);
        }
    }
}
