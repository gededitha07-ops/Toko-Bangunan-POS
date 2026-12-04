package id.tokobangunan.pos;

import android.Manifest;
import android.app.Activity;
import android.os.Bundle;
import android.os.Build;
import android.content.pm.PackageManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.JavascriptInterface;
import android.view.View;
import android.annotation.SuppressLint;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends Activity {

    private WebView webView;
    private BluetoothSocket bluetoothSocket;
    private OutputStream outputStream;

    private BluetoothAdapter bluetoothAdapter;

    private static final int REQUEST_BT = 100;
    private static final UUID SPP_UUID = UUID.fromString(
        "00001101-0000-1000-8000-00805F9B34FB"
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        );

        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();

        webView = new WebView(this);
        webView.setBackgroundColor(0xFFF5F7FA);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);

        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());

        webView.addJavascriptInterface(
            new BluetoothBridge(), "AndroidPrinter"
        );

        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");
    }

    private boolean hasBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= 31) {
            return checkSelfPermission(
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private boolean requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= 31 &&
            !hasBluetoothPermission()) {

            runOnUiThread(() -> requestPermissions(
                new String[]{
                    Manifest.permission.BLUETOOTH_CONNECT
                },
                REQUEST_BT
            ));

            return false;
        }
        return true;
    }

    private class BluetoothBridge {

        @JavascriptInterface
        public String requestPermission() {
            if (requestBluetoothPermission()) {
                return "GRANTED";
            }
            return "REQUESTED";
        }

        @SuppressLint("MissingPermission")
        @JavascriptInterface
        public String getPairedPrinters() {

            if (!hasBluetoothPermission()) {
                return "{\"error\":\"PERMISSION_REQUIRED\"}";
            }

            if (bluetoothAdapter == null) {
                return "{\"error\":\"BLUETOOTH_NOT_SUPPORTED\"}";
            }

            if (!bluetoothAdapter.isEnabled()) {
                return "{\"error\":\"BLUETOOTH_OFF\"}";
            }

            try {
                Set<BluetoothDevice> devices =
                    bluetoothAdapter.getBondedDevices();

                JSONArray result = new JSONArray();

                for (BluetoothDevice device : devices) {
                    JSONObject item = new JSONObject();
                    item.put("name", device.getName());
                    item.put("address", device.getAddress());
                    result.put(item);
                }

                return result.toString();

            } catch (Exception e) {
                return "{\"error\":\"" + e.getMessage() + "\"}";
            }
        }

        @SuppressLint("MissingPermission")
        @JavascriptInterface
        public String connectPrinter(String address) {

            if (!hasBluetoothPermission()) {
                return "PERMISSION_REQUIRED";
            }

            try {
                closePrinter();

                BluetoothDevice device =
                    bluetoothAdapter.getRemoteDevice(address);

                bluetoothAdapter.cancelDiscovery();

                bluetoothSocket =
                    device.createRfcommSocketToServiceRecord(SPP_UUID);

                bluetoothSocket.connect();

                outputStream = bluetoothSocket.getOutputStream();

                return "CONNECTED";

            } catch (Exception e) {
                closePrinter();
                return "ERROR: " + e.getMessage();
            }
        }

        @JavascriptInterface
        public String printRaw(String data) {

            try {
                if (outputStream == null ||
                    bluetoothSocket == null ||
                    !bluetoothSocket.isConnected()) {
                    return "PRINTER_NOT_CONNECTED";
                }

                byte[] bytes = data.getBytes(
                    Charset.forName("CP437")
                );

                outputStream.write(bytes);
                outputStream.flush();

                return "PRINT_SUCCESS";

            } catch (Exception e) {
                return "PRINT_ERROR: " + e.getMessage();
            }
        }

        @JavascriptInterface
        public String disconnectPrinter() {
            closePrinter();
            return "DISCONNECTED";
        }
    }

    private void closePrinter() {
        try {
            if (outputStream != null) {
                outputStream.close();
                outputStream = null;
            }
        } catch (Exception ignored) {}

        try {
            if (bluetoothSocket != null) {
                bluetoothSocket.close();
                bluetoothSocket = null;
            }
        } catch (Exception ignored) {}
    }

    @Override
    protected void onDestroy() {
        closePrinter();

        if (webView != null) {
            webView.destroy();
        }

        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
