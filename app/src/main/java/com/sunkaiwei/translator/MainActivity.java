package com.sunkaiwei.translator;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int REQ_SPEECH = 1001;
    private static final int REQ_AUDIO_PERM = 1002;

    private TextView zhText;
    private TextView viText;
    private EditText manualInput;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String lastVi = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 72, 48, 48);

        TextView title = new TextView(this);
        title.setText("中越随身翻译");
        title.setTextSize(24);
        root.addView(title);

        Button talk = new Button(this);
        talk.setText("点击说话（中文）");
        talk.setTextSize(20);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 180);
        lp.topMargin = 36;
        root.addView(talk, lp);
        talk.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startSpeech();
            }
        });

        TextView zhLabel = new TextView(this);
        zhLabel.setText("中文");
        zhLabel.setTextSize(12);
        zhLabel.setTextColor(0xFF888888);
        root.addView(zhLabel);

        zhText = new TextView(this);
        zhText.setText("—");
        zhText.setTextSize(20);
        root.addView(zhText);

        TextView viLabel = new TextView(this);
        viLabel.setText("Tiếng Việt");
        viLabel.setTextSize(12);
        viLabel.setTextColor(0xFF888888);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp2.topMargin = 28;
        root.addView(viLabel, lp2);

        viText = new TextView(this);
        viText.setText("—");
        viText.setTextSize(26);
        viText.setTextColor(0xFF0A6B3D);
        root.addView(viText);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp3.topMargin = 28;
        root.addView(btnRow, lp3);

        Button speak = new Button(this);
        speak.setText("朗读越南语");
        speak.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                speakVi();
            }
        });
        btnRow.addView(speak, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        Button clear = new Button(this);
        clear.setText("清空");
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                zhText.setText("—");
                viText.setText("—");
                lastVi = "";
            }
        });
        btnRow.addView(clear, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        TextView manualLabel = new TextView(this);
        manualLabel.setText("语音识别不可用时手动输入");
        manualLabel.setTextSize(12);
        manualLabel.setTextColor(0xFF888888);
        LinearLayout.LayoutParams lp4 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp4.topMargin = 36;
        root.addView(manualLabel, lp4);

        manualInput = new EditText(this);
        manualInput.setHint("输入中文");
        root.addView(manualInput);

        Button translateBtn = new Button(this);
        translateBtn.setText("翻译");
        translateBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String t = manualInput.getText().toString().trim();
                if (t.length() > 0) {
                    zhText.setText(t);
                    translate(t);
                }
            }
        });
        root.addView(translateBtn);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS) {
                    int r = tts.setLanguage(new Locale("vi", "VN"));
                    ttsReady = (r != TextToSpeech.LANG_MISSING_DATA
                            && r != TextToSpeech.LANG_NOT_SUPPORTED);
                    if (!ttsReady) {
                        Toast.makeText(MainActivity.this,
                                "系统缺少越南语语音包，只能看文字",
                                Toast.LENGTH_LONG).show();
                    }
                }
            }
        });
    }

    private void startSpeech() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},
                    REQ_AUDIO_PERM);
            return;
        }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "请说中文");
        try {
            startActivityForResult(i, REQ_SPEECH);
        } catch (Exception e) {
            Toast.makeText(this, "系统没有语音识别服务", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        if (req == REQ_AUDIO_PERM && results.length > 0
                && results[0] == PackageManager.PERMISSION_GRANTED) {
            startSpeech();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_SPEECH && res == RESULT_OK && data != null) {
            ArrayList<String> list = data.getStringArrayListExtra(
                    RecognizerIntent.EXTRA_RESULTS);
            if (list != null && !list.isEmpty()) {
                String text = list.get(0);
                zhText.setText(text);
                translate(text);
            }
        }
    }

    private void translate(final String text) {
        viText.setText("翻译中...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String out;
                try {
                    String url = "https://api.mymemory.translated.net/get?q="
                            + URLEncoder.encode(text, "UTF-8")
                            + "&langpair=zh-CN|vi";
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(10000);
                    c.setRequestProperty("User-Agent", "Mozilla/5.0");
                    BufferedReader r = new BufferedReader(
                            new InputStreamReader(c.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = r.readLine()) != null) {
                        sb.append(line);
                    }
                    r.close();
                    JSONObject j = new JSONObject(sb.toString());
                    out = j.getJSONObject("responseData").optString("translatedText", "");
                    out = out.replace("&quot;", "\"")
                            .replace("&#39;", "'")
                            .replace("&amp;", "&");
                } catch (Exception e) {
                    out = "翻译失败：" + e.getMessage();
                }
                final String result = out;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        viText.setText(result);
                        if (result.length() > 0 && !result.startsWith("翻译失败")) {
                            lastVi = result;
                        }
                    }
                });
            }
        }).start();
    }

    private void speakVi() {
        if (lastVi.length() == 0) {
            Toast.makeText(this, "先翻译一句", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!ttsReady) {
            Toast.makeText(this, "系统缺少越南语语音包，无法朗读",
                    Toast.LENGTH_LONG).show();
            return;
        }
        tts.speak(lastVi, TextToSpeech.QUEUE_FLUSH, null);
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.shutdown();
        }
        super.onDestroy();
    }
}
