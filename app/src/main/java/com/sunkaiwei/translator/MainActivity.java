package com.sunkaiwei.translator;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int REQ_AUDIO_PERM = 1002;

    private TextView zhText;
    private TextView viText;
    private TextView sub;
    private EditText manualInput;
    private Button talk;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String lastVi = "";

    private final Map<String, String> dict = new HashMap<>();
    private int maxKeyLen = 1;

    private OfflineRecognizer recognizer = null;
    private volatile boolean recording = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        loadDict();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 72, 48, 48);

        TextView title = new TextView(this);
        title.setText("中越随身翻译（离线）");
        title.setTextSize(24);
        root.addView(title);

        sub = new TextView(this);
        sub.setText("词库 " + dict.size() + " 条 · 加载模型中…");
        sub.setTextSize(12);
        sub.setTextColor(0xFF888888);
        root.addView(sub);

        talk = new Button(this);
        talk.setText("加载语音模型…");
        talk.setTextSize(20);
        talk.setEnabled(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 180);
        lp.topMargin = 36;
        root.addView(talk, lp);
        talk.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (recording) {
                    stopRec();
                } else {
                    startRec();
                }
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
        manualLabel.setText("识别结果在这里，可修改；改完点翻译");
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
                    tts.setLanguage(new Locale("vi", "VN"));
                    Locale cur = tts.getLanguage();
                    ttsReady = cur != null && "vi".equals(cur.getLanguage());
                    if (!ttsReady) {
                        Toast.makeText(MainActivity.this,
                                "没有越南语语音包，朗读已关闭（避免读成拼音）",
                                Toast.LENGTH_LONG).show();
                    }
                }
            }
        });

        loadModel();
    }

    private File modelDir() {
        return new File(getExternalFilesDir(null), "sensevoice");
    }

    private void loadModel() {
        final File dir = modelDir();
        final File model = new File(dir, "model.int8.onnx");
        final File tokens = new File(dir, "tokens.txt");
        if (!model.exists() || !tokens.exists()) {
            talk.setText("缺少语音模型");
            sub.setText("把 model.int8.onnx 和 tokens.txt 放进:\n"
                    + dir.getAbsolutePath());
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    OfflineRecognizerConfig config = new OfflineRecognizerConfig();
                    config.setFeatConfig(new FeatureConfig(16000, 80, 0f));
                    OfflineModelConfig mc = new OfflineModelConfig();
                    OfflineSenseVoiceModelConfig sv = new OfflineSenseVoiceModelConfig();
                    sv.setModel(model.getAbsolutePath());
                    sv.setLanguage("zh");
                    sv.setUseInverseTextNormalization(true);
                    mc.setSenseVoice(sv);
                    mc.setTokens(tokens.getAbsolutePath());
                    mc.setNumThreads(2);
                    mc.setProvider("cpu");
                    config.setModelConfig(mc);
                    config.setDecodingMethod("greedy_search");
                    recognizer = new OfflineRecognizer(getAssets(), config);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            talk.setText("点击说话（中文）");
                            talk.setEnabled(true);
                            sub.setText("词库 " + dict.size()
                                    + " 条 · SenseVoice · 无需网络");
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            talk.setText("模型加载失败");
                            sub.setText("模型加载失败: " + e.getMessage());
                            Toast.makeText(MainActivity.this,
                                    "模型加载失败: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }).start();
    }

    private void startRec() {
        if (recognizer == null) {
            Toast.makeText(this, "模型还没就绪", Toast.LENGTH_SHORT).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},
                    REQ_AUDIO_PERM);
            return;
        }
        recording = true;
        talk.setText("正在听… 说完点这里");
        new Thread(new Runnable() {
            @Override
            public void run() {
                AudioRecord ar = null;
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                String text = "";
                try {
                    int rate = 16000;
                    int bufSize = AudioRecord.getMinBufferSize(rate,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT);
                    if (bufSize <= 0) {
                        bufSize = 8192;
                    }
                    ar = new AudioRecord(MediaRecorder.AudioSource.MIC, rate,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT, bufSize * 2);
                    ar.startRecording();
                    byte[] buf = new byte[4096];
                    while (recording) {
                        int n = ar.read(buf, 0, buf.length);
                        if (n > 0) {
                            baos.write(buf, 0, n);
                        }
                    }
                    byte[] raw = baos.toByteArray();
                    float[] samples = new float[raw.length / 2];
                    for (int i = 0; i < samples.length; i++) {
                        short s = (short) ((raw[2 * i] & 0xFF)
                                | (raw[2 * i + 1] << 8));
                        samples[i] = s / 32768.0f;
                    }
                    OfflineStream stream = recognizer.createStream();
                    stream.acceptWaveform(samples, 16000);
                    recognizer.decode(stream);
                    text = recognizer.getResult(stream).getText();
                    stream.release();
                    text = text.replaceAll("<\\|[^|]*\\|>", "").trim();
                } catch (Exception e) {
                    android.util.Log.e("TRANS", "rec err", e);
                } finally {
                    if (ar != null) {
                        try {
                            ar.stop();
                        } catch (Exception ignored) {
                        }
                        ar.release();
                    }
                }
                final String result = text;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        talk.setText("点击说话（中文）");
                        if (result.length() > 0) {
                            zhText.setText(result);
                            manualInput.setText(result);
                            translate(result);
                        } else {
                            Toast.makeText(MainActivity.this,
                                    "没听清，再试一次", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void stopRec() {
        recording = false;
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        if (req == REQ_AUDIO_PERM && results.length > 0
                && results[0] == PackageManager.PERMISSION_GRANTED) {
            startRec();
        }
    }

    private void loadDict() {
        try {
            BufferedReader r = new BufferedReader(
                    new InputStreamReader(getAssets().open("dict.tsv"), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab <= 0) {
                    continue;
                }
                String k = line.substring(0, tab).trim();
                String v = line.substring(tab + 1).trim();
                if (k.length() > 0 && v.length() > 0) {
                    dict.put(k, v);
                    if (k.length() > maxKeyLen) {
                        maxKeyLen = k.length();
                    }
                }
            }
            r.close();
        } catch (Exception e) {
            Toast.makeText(this, "词典加载失败: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private String translateOffline(String raw) {
        String t = raw.trim();
        String[] punct = {"？", "?", "！", "!", "。", ".", "，", ",", "、", " "};
        for (String p : punct) {
            t = t.replace(p, "");
        }
        if (t.length() == 0) {
            return "";
        }
        String exact = dict.get(t);
        if (exact != null) {
            return exact;
        }

        StringBuilder sb = new StringBuilder();
        int i = 0;
        int unknown = 0;
        while (i < t.length()) {
            String best = null;
            int bl = 0;
            int maxLen = Math.min(maxKeyLen, t.length() - i);
            for (int len = maxLen; len >= 1; len--) {
                String sub2 = t.substring(i, i + len);
                String v = dict.get(sub2);
                if (v != null) {
                    best = v;
                    bl = len;
                    break;
                }
            }
            if (best != null) {
                if (sb.length() > 0) {
                    sb.append(" ");
                }
                sb.append(best);
                i += bl;
            } else {
                sb.append(t.charAt(i));
                i++;
                unknown++;
            }
        }
        String out = sb.toString().trim();
        if (out.length() == 0) {
            return "（词库中没有这句）";
        }
        if (unknown * 2 > t.length()) {
            return out + "\n\n（离线词典直译，仅供参考）";
        }
        return out;
    }

    private void translate(String text) {
        String out = translateOffline(text);
        viText.setText(out);
        if (out.length() > 0 && !out.startsWith("（词库中没有")) {
            lastVi = out.replace("\n\n（离线词典直译，仅供参考）", "");
        }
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
        recording = false;
        if (recognizer != null) {
            recognizer.release();
        }
        if (tts != null) {
            tts.shutdown();
        }
        super.onDestroy();
    }
}
