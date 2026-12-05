package com.localmouse.touchpad;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

public class MainActivity extends Activity {

    private TextView tvDeviceName;
    private Button btnConnect;
    private InetAddress stickIp = null;
    private final int PORT = 9876;
    private DatagramSocket udpSocket;
    private Handler uiHandler = new Handler(Looper.getMainLooper());

    private float lastX, lastY;
    private long downTime;
    private boolean isMoved = false;
    private boolean isDragging = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        try {
            udpSocket = new DatagramSocket();
            udpSocket.setBroadcast(true);
            udpSocket.setSoTimeout(1500);
        } catch (Exception e) {
            e.printStackTrace();
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#E5E7EB"));
        root.setPadding(16, 16, 16, 16);

        // 1. ВЕРХНЯЯ ПАНЕЛЬ (*имя устр.* + кнопка Соединить)
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(8, 4, 8, 12);

        tvDeviceName = new TextView(this);
        tvDeviceName.setText("*не подключено*");
        tvDeviceName.setTextSize(16);
        tvDeviceName.setTypeface(null, Typeface.BOLD);
        tvDeviceName.setTextColor(Color.parseColor("#111827"));
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(tvDeviceName, nameParams);

        btnConnect = new Button(this);
        btnConnect.setText("Соединить");
        btnConnect.setTextColor(Color.WHITE);
        btnConnect.setBackground(makeBox("#374151", "#1F2937", 12));
        btnConnect.setPadding(24, 8, 24, 8);
        btnConnect.setOnClickListener(v -> discoverStick());
        topBar.addView(btnConnect);

        root.addView(topBar);

        // 2. ДВЕ ВЕРХНИЕ КНОПКИ МЫШИ (Левая <- и Правая ->)
        LinearLayout mouseBtnsRow = new LinearLayout(this);
        mouseBtnsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnsRowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64));
        btnsRowParams.bottomMargin = dp(8);

        Button btnLeft = new Button(this);
        btnLeft.setText("←");
        btnLeft.setTextSize(22);
        btnLeft.setTextColor(Color.BLACK);
        btnLeft.setBackground(makeBox("#D1D5DB", "#4B5563", 12));
        LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        leftParams.rightMargin = dp(4);
        btnLeft.setOnClickListener(v -> sendCmd("CLICK"));
        btnLeft.setOnLongClickListener(v -> {
            isDragging = !isDragging;
            sendCmd(isDragging ? "DRAG_START" : "DRAG_END");
            btnLeft.setBackground(makeBox(isDragging ? "#93C5FD" : "#D1D5DB", "#4B5563", 12));
            return true;
        });

        Button btnRight = new Button(this);
        btnRight.setText("→");
        btnRight.setTextSize(22);
        btnRight.setTextColor(Color.BLACK);
        btnRight.setBackground(makeBox("#D1D5DB", "#4B5563", 12));
        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        rightParams.leftMargin = dp(4);
        btnRight.setOnClickListener(v -> sendCmd("BACK"));

        mouseBtnsRow.addView(btnLeft, leftParams);
        mouseBtnsRow.addView(btnRight, rightParams);
        root.addView(mouseBtnsRow, btnsRowParams);

        // 3. ОСНОВНАЯ ЧАСТЬ: СЕРОЕ ОКОШКО ТАЧПАДА + ПОЛОСА SCROLL СПРАВА
        LinearLayout bodyRow = new LinearLayout(this);
        bodyRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);

        View touchpadView = new View(this);
        touchpadView.setBackground(makeBox("#9CA3AF", "#4B5563", 16));
        LinearLayout.LayoutParams padParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        padParams.rightMargin = dp(8);

        touchpadView.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = event.getX();
                    lastY = event.getY();
                    downTime = System.currentTimeMillis();
                    isMoved = false;
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float dx = event.getX() - lastX;
                    float dy = event.getY() - lastY;
                    if (Math.abs(dx) > 2 || Math.abs(dy) > 2) {
                        isMoved = true;
                        sendCmd("MOVE:" + Math.round(dx * 1.8f) + ":" + Math.round(dy * 1.8f));
                        lastX = event.getX();
                        lastY = event.getY();
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                    long pressDuration = System.currentTimeMillis() - downTime;
                    if (!isMoved && pressDuration < 250) {
                        sendCmd("CLICK");
                    }
                    return true;
            }
            return false;
        });

        bodyRow.addView(touchpadView, padParams);

        LinearLayout scrollCol = new LinearLayout(this);
        scrollCol.setOrientation(LinearLayout.VERTICAL);
        scrollCol.setGravity(Gravity.CENTER);
        scrollCol.setBackground(makeBox("#D1D5DB", "#4B5563", 16));
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(dp(56), LinearLayout.LayoutParams.MATCH_PARENT);

        Button btnScrollUp = new Button(this);
        btnScrollUp.setText("^");
        btnScrollUp.setTextSize(20);
        btnScrollUp.setBackgroundColor(Color.TRANSPARENT);
        btnScrollUp.setOnClickListener(v -> sendCmd("SCROLL:UP"));

        TextView tvScrollLabel = new TextView(this);
        tvScrollLabel.setText("S\nC\nR\nO\nL\nL");
        tvScrollLabel.setGravity(Gravity.CENTER);
        tvScrollLabel.setTextSize(13);
        tvScrollLabel.setTypeface(null, Typeface.BOLD);
        tvScrollLabel.setTextColor(Color.parseColor("#374151"));
        LinearLayout.LayoutParams lblParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);

        Button btnScrollDown = new Button(this);
        btnScrollDown.setText("v");
        btnScrollDown.setTextSize(18);
        btnScrollDown.setBackgroundColor(Color.TRANSPARENT);
        btnScrollDown.setOnClickListener(v -> sendCmd("SCROLL:DOWN"));

        scrollCol.addView(btnScrollUp, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(64)));
        scrollCol.addView(tvScrollLabel, lblParams);
        scrollCol.addView(btnScrollDown, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(64)));

        bodyRow.addView(scrollCol, scrollParams);
        root.addView(bodyRow, bodyParams);

        setContentView(root);
    }

    private void discoverStick() {
        tvDeviceName.setText("*поиск стика...*");
        new Thread(() -> {
            try {
                byte[] sendData = "KITOS_DISCOVER".getBytes("UTF-8");
                DatagramPacket sendPacket = new DatagramPacket(
                        sendData, sendData.length, InetAddress.getByName("255.255.255.255"), PORT);
                udpSocket.send(sendPacket);

                byte[] recvBuf = new byte[256];
                DatagramPacket receivePacket = new DatagramPacket(recvBuf, recvBuf.length);
                udpSocket.receive(receivePacket);

                String msg = new String(receivePacket.getData(), 0, receivePacket.getLength(), "UTF-8");
                if (msg.startsWith("KITOS_OK:")) {
                    stickIp = receivePacket.getAddress();
                    String devName = msg.substring(9);
                    uiHandler.post(() -> {
                        tvDeviceName.setText("*" + devName + "*");
                        btnConnect.setText("Подключено");
                    });
                }
            } catch (Exception e) {
                uiHandler.post(() -> tvDeviceName.setText("*стик не найден*"));
            }
        }).start();
    }

    private void sendCmd(String cmd) {
        if (stickIp == null || udpSocket == null) return;
        new Thread(() -> {
            try {
                byte[] data = cmd.getBytes("UTF-8");
                DatagramPacket packet = new DatagramPacket(data, data.length, stickIp, PORT);
                udpSocket.send(packet);
            } catch (Exception ignored) {}
        }).start();
    }

    private GradientDrawable makeBox(String fillHex, String strokeHex, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(fillHex));
        gd.setStroke(dp(2), Color.parseColor(strokeHex));
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private int dp(int val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }
}
