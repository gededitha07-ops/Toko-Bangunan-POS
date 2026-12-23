package id.tokobangunan.pos;

import android.content.Intent;
import android.net.Uri;
import java.io.InputStream;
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
import android.print.PrintManager;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.webkit.WebChromeClient;
import android.webkit.JavascriptInterface;
import android.view.View;
import android.annotation.SuppressLint;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.io.ByteArrayOutputStream;

public class MainActivity extends Activity {

    private WebView webView;
    private BluetoothAdapter bluetoothAdapter;
    private BluetoothSocket bluetoothSocket;
    private OutputStream outputStream;

    private final ExecutorService printerExecutor =
        Executors.newSingleThreadExecutor();

    private static final int REQUEST_BT = 100;
    private static final int REQUEST_CREATE_BACKUP = 200;
private static final int REQUEST_OPEN_BACKUP = 201;

private String pendingBackupJson;
private String pendingBackupName;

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
        webView.addJavascriptInterface(
    new BackupBridge(), "AndroidBackup"
);
        webView.addJavascriptInterface(
    new ReportBridge(), "AndroidReport"
);

        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");
    }

    private boolean hasBluetoothPermission() {
    if (Build.VERSION.SDK_INT >= 31) {
        return checkSelfPermission(
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
        &&
        checkSelfPermission(
            Manifest.permission.BLUETOOTH_SCAN
        ) == PackageManager.PERMISSION_GRANTED;
    }
    return true;
}

private boolean requestBluetoothPermission() {
    if (Build.VERSION.SDK_INT >= 31 &&
        !hasBluetoothPermission()) {

        runOnUiThread(() -> requestPermissions(
            new String[]{
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            },
            REQUEST_BT
        ));

        return false;
    }

    return true;
}
    
@Override
public void onRequestPermissionsResult(
    int requestCode,
    String[] permissions,
    int[] grantResults
) {
    super.onRequestPermissionsResult(
        requestCode,
        permissions,
        grantResults
    );

    if (requestCode == REQUEST_BT) {

        boolean allGranted =
            grantResults.length >= 2 &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED &&
            grantResults[1] == PackageManager.PERMISSION_GRANTED;

        if (allGranted) {

            webView.evaluateJavascript(
                "reconnectBluetoothPrinter();",
                null
            );

        } else {

            webView.evaluateJavascript(
                "alert('Izin Bluetooth Connect dan Scan harus diizinkan untuk menghubungkan printer.');",
                null
            );
        }
    }
}
    
    private synchronized void closePrinter() {

        try {
            if (outputStream != null) {
                outputStream.close();
            }
        } catch (Exception ignored) {}

        try {
            if (bluetoothSocket != null) {
                bluetoothSocket.close();
            }
        } catch (Exception ignored) {}

        outputStream = null;
        bluetoothSocket = null;
    }
private class ReportBridge {

    @JavascriptInterface
    public void printReport(String reportHtml) {

        runOnUiThread(() -> {

            try {

                WebView printWebView = new WebView(MainActivity.this);

                printWebView.loadDataWithBaseURL(
                    null,
                    reportHtml,
                    "text/HTML",
                    "UTF-8",
                    null
                );

                printWebView.setWebViewClient(
                    new WebViewClient() {

                        @Override
                        public void onPageFinished(
                            WebView view,
                            String url
                        ) {

                            PrintManager printManager =
                                (PrintManager) getSystemService(
                                    PRINT_SERVICE
                                );

                            PrintDocumentAdapter adapter =
                                view.createPrintDocumentAdapter(
                                    "Laporan Toko Bangunan"
                                );

                            printManager.print(
                                "Laporan Toko Bangunan",
                                adapter,
                                new PrintAttributes.Builder()
                                    .setMediaSize(
                                        PrintAttributes.MediaSize.ISO_A4
                                    )
                                    .setColorMode(
                                        PrintAttributes.COLOR_MODE_COLOR
                                    )
                                    .build()
                            );
                        }
                    }
                );

            } catch (Exception e) {

                webView.evaluateJavascript(
                    "alert('Gagal membuka cetak laporan.');",
                    null
                );

            }
        });
    }
}
private class BackupBridge {

    @JavascriptInterface
    public void saveBackup(String json, String fileName) {
        pendingBackupJson = json;
        pendingBackupName = fileName;

        runOnUiThread(() -> {
            try {
                Intent intent = new Intent(
                    Intent.ACTION_CREATE_DOCUMENT
                );

                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("application/json");
                intent.putExtra(
                    Intent.EXTRA_TITLE,
                    pendingBackupName
                );

                startActivityForResult(
                    intent,
                    REQUEST_CREATE_BACKUP
                );

            } catch (Exception e) {
                webView.evaluateJavascript(
                    "alert('Tidak dapat membuka penyimpanan file.');",
                    null
                );
            }
        });
    }

    @JavascriptInterface
    public void openBackup() {
        runOnUiThread(() -> {
            try {
                Intent intent = new Intent(
                    Intent.ACTION_OPEN_DOCUMENT
                );

                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("application/json");

                startActivityForResult(
                    intent,
                    REQUEST_OPEN_BACKUP
                );

            } catch (Exception e) {
                webView.evaluateJavascript(
                    "alert('Tidak dapat membuka pemilih file.');",
                    null
                );
            }
        });
    }
}

    private class BluetoothBridge {

        @JavascriptInterface
        public String requestPermission() {
            return requestBluetoothPermission()
                ? "GRANTED" : "REQUESTED";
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

            try {
                if (!bluetoothAdapter.isEnabled()) {
                    return "{\"error\":\"BLUETOOTH_OFF\"}";
                }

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
                return "{\"error\":\"READ_FAILED\"}";
            }
        }

        
@SuppressLint("MissingPermission")
@JavascriptInterface
public String connectPrinter(String address) {

    if (!hasBluetoothPermission()) {
        return "PERMISSION_REQUIRED";
    }

    if (bluetoothAdapter == null) {
        return "BLUETOOTH_NOT_SUPPORTED";
    }

    if (!bluetoothAdapter.isEnabled()) {
        return "BLUETOOTH_OFF";
    }

    final BluetoothSocket[] candidate =
        new BluetoothSocket[1];

    try {
        BluetoothDevice device =
            bluetoothAdapter.getRemoteDevice(address);

        bluetoothAdapter.cancelDiscovery();

        Future<Boolean> task = printerExecutor.submit(() -> {

            closePrinter();

            BluetoothSocket socket = null;

            // COBA SECURE RFCOMM
            try {
                socket =
                    device.createRfcommSocketToServiceRecord(
                        SPP_UUID
                    );

                candidate[0] = socket;
                socket.connect();

            } catch (Exception firstError) {

                try {
                    if (socket != null) socket.close();
                } catch (Exception ignored) {}

                socket = null;
            }

            // JIKA GAGAL, COBA INSECURE RFCOMM
            if (socket == null || !socket.isConnected()) {

                socket =
                    device.createInsecureRfcommSocketToServiceRecord(
                        SPP_UUID
                    );

                candidate[0] = socket;
                socket.connect();
            }

            synchronized (MainActivity.this) {
                bluetoothSocket = socket;
                outputStream = socket.getOutputStream();
            }

            return true;
        });

        task.get(30, TimeUnit.SECONDS);

        return "CONNECTED";

    } catch (TimeoutException e) {

        try {
            if (candidate[0] != null) {
                candidate[0].close();
            }
        } catch (Exception ignored) {}

        return "CONNECTION_TIMEOUT";

    
} catch (Exception e) {

    try {
        if (candidate[0] != null) {
            candidate[0].close();
        }
    } catch (Exception ignored) {}

    closePrinter();

    return "CONNECTION_FAILED: " +
        e.getClass().getSimpleName() +
        " - " + e.getMessage();
}
}
    
        @JavascriptInterface
        public String printRaw(String data) {

            final OutputStream stream;

            synchronized (MainActivity.this) {
                if (bluetoothSocket == null ||
                    !bluetoothSocket.isConnected() ||
                    outputStream == null) {
                    return "PRINTER_NOT_CONNECTED";
                }

                stream = outputStream;
            }

            try {
                byte[] bytes = data.getBytes(
                    Charset.forName("CP437")
                );

                Future<Boolean> task = printerExecutor.submit(() -> {
                    stream.write(bytes);
                    stream.flush();
                    return true;
                });

                task.get(10, TimeUnit.SECONDS);

                return "PRINT_SUCCESS";

            } catch (TimeoutException e) {
                return "PRINT_TIMEOUT";

            } catch (Exception e) {
                return "PRINT_ERROR";
            }
        }

        @JavascriptInterface
        public String disconnectPrinter() {

            try {
                Future<?> task = printerExecutor.submit(() -> {
                    closePrinter();
                });

                task.get(5, TimeUnit.SECONDS);

                return "DISCONNECTED";

            } catch (Exception e) {
                closePrinter();
                return "DISCONNECT_ERROR";
            }
        }
    }
   
@Override
protected void onActivityResult(
    int requestCode,
    int resultCode,
    Intent data
) {
    super.onActivityResult(requestCode, resultCode, data);

    if (requestCode == REQUEST_CREATE_BACKUP) {

        if (resultCode == RESULT_OK &&
            data != null &&
            data.getData() != null) {

            try {
                Uri uri = data.getData();

                try (OutputStream stream =
                    getContentResolver().openOutputStream(uri)) {

                    if (stream == null) {
                        throw new Exception("File tidak dapat dibuka.");
                    }

                    stream.write(
                        pendingBackupJson.getBytes("UTF-8")
                    );
                    stream.flush();
                }

                webView.evaluateJavascript(
                    "alert('Backup berhasil disimpan.');",
                    null
                );

            } catch (Exception e) {
                webView.evaluateJavascript(
                    "alert(" +
                    JSONObject.quote("Gagal menyimpan backup: " + e.getMessage()) +
                    ");",
                    null
                );
            }
        }

        pendingBackupJson = null;
        pendingBackupName = null;
    }

    else if (requestCode == REQUEST_OPEN_BACKUP) {

        if (resultCode == RESULT_OK &&
            data != null &&
            data.getData() != null) {

            try {
                Uri uri = data.getData();
                ByteArrayOutputStream output =
                    new ByteArrayOutputStream();

                try (InputStream input =
                    getContentResolver().openInputStream(uri)) {

                    if (input == null) {
                        throw new Exception("File tidak dapat dibaca.");
                    }

                    byte[] buffer = new byte[8192];
                    int length;

                    while ((length = input.read(buffer)) != -1) {
                        output.write(buffer, 0, length);
                    }
                }

                String backupText =
                    output.toString("UTF-8");

                webView.evaluateJavascript(
                    "(function(){try{" +
                    "applyBackupData(" +
                    JSONObject.quote(backupText) +
                    ");" +
                    "}catch(e){alert(" +
                    JSONObject.quote("Restore gagal: ") +
                    "+e.message);}})();",
                    null
                );

            } catch (Exception e) {
                webView.evaluateJavascript(
                    "alert(" +
                    JSONObject.quote("Gagal membaca backup: " + e.getMessage()) +
                    ");",
                    null
                );
            }
        }
    }
}
 
@Override
public void onConfigurationChanged(
    android.content.res.Configuration newConfig
) {
    super.onConfigurationChanged(newConfig);
}
    @Override
    protected void onDestroy() {

        closePrinter();

        printerExecutor.shutdownNow();

        if (webView != null) {
            webView.destroy();
            webView = null;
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
