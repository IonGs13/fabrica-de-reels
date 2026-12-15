package com.jony.studio6;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import java.util.ArrayList;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.JavascriptInterface;
import android.content.ContentValues;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.widget.Toast;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private static final int FILE_REQUEST = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                fileCallback = callback;
                Intent intent = params.createIntent();
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try {
                    startActivityForResult(intent, FILE_REQUEST);
                    return true;
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
            }
        });
        web.addJavascriptInterface(new Puente(), "Android");
        web.loadUrl("file:///android_asset/index.html");
    }

    public class Puente {
        private OutputStream salidaVideo;
        private Uri uriVideo;

        // Guardado por pedacitos: la pagina manda el video en partes chicas
        // y aqui se va juntando en UN solo archivo en Descargas.
        @JavascriptInterface
        public boolean iniciarGuardado(String nombre, String tipo) {
            try {
                ContentValues valores = new ContentValues();
                valores.put(MediaStore.Downloads.DISPLAY_NAME, nombre);
                valores.put(MediaStore.Downloads.MIME_TYPE, tipo);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    valores.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    valores.put(MediaStore.Downloads.IS_PENDING, 1);
                }
                uriVideo = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores);
                if (uriVideo == null) return false;
                salidaVideo = getContentResolver().openOutputStream(uriVideo);
                return salidaVideo != null;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean enviarPedazo(String base64) {
            try {
                if (salidaVideo == null) return false;
                salidaVideo.write(Base64.decode(base64, Base64.DEFAULT));
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean terminarGuardado() {
            try {
                if (salidaVideo == null) return false;
                salidaVideo.flush();
                salidaVideo.close();
                salidaVideo = null;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uriVideo != null) {
                    ContentValues valores = new ContentValues();
                    valores.put(MediaStore.Downloads.IS_PENDING, 0);
                    getContentResolver().update(uriVideo, valores, null, null);
                }
                runOnUiThread(() -> Toast.makeText(MainActivity.this,
                    "Video guardado en Descargas", Toast.LENGTH_LONG).show());
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void guardarVideo(String base64, String nombre, String tipo) {
            try {
                byte[] datos = Base64.decode(base64, Base64.DEFAULT);
                ContentValues valores = new ContentValues();
                valores.put(MediaStore.Downloads.DISPLAY_NAME, nombre);
                valores.put(MediaStore.Downloads.MIME_TYPE, tipo);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    valores.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                }
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores);
                OutputStream salida = getContentResolver().openOutputStream(uri);
                salida.write(datos);
                salida.close();
                runOnUiThread(() -> Toast.makeText(MainActivity.this,
                    "Video guardado en Descargas", Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this,
                    "No se pudo guardar el video", Toast.LENGTH_LONG).show());
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_REQUEST && fileCallback != null) {
            Uri[] resultado = null;
            if (resultCode == RESULT_OK && data != null) {
                // En Xiaomi/MIUI las imagenes multiples vienen en ClipData,
                // no en data.getData(): hay que leerlas una por una.
                ArrayList<Uri> uris = new ArrayList<>();
                ClipData clip = data.getClipData();
                if (clip != null) {
                    for (int i = 0; i < clip.getItemCount(); i++) {
                        Uri uri = clip.getItemAt(i).getUri();
                        if (uri != null) uris.add(uri);
                    }
                }
                if (uris.isEmpty() && data.getData() != null) {
                    uris.add(data.getData());
                }
                for (Uri uri : uris) {
                    try {
                        getContentResolver().takePersistableUriPermission(
                            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (Exception e) {
                        // Si el selector no da permiso permanente, el temporal alcanza.
                    }
                }
                if (!uris.isEmpty()) {
                    resultado = uris.toArray(new Uri[0]);
                }
            }
            if (resultado == null) {
                resultado = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            }
            fileCallback.onReceiveValue(resultado);
            fileCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }
}
