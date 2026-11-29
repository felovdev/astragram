package com.astragram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.core.media.MediaPlanner;
import com.astragram.core.text.TextNormalizer;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.Locale;

/** Media/audio workshop: audio extraction, GIF planning, subtitles and local TTS. */
public class AstraMediaToolsActivity extends AstraBaseActivity {

    private static final int REQUEST_VIDEO = 4711;

    private EditText ttsInput;
    private TextToSpeech tts;

    @Override
    protected String getTitle() {
        return "Медиа и аудио";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();

        AstraUi.sectionHeader(context, content, "Видео → аудио");
        LinearLayout audio = AstraUi.card(context);
        audio.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        audio.addView(AstraUi.text(context,
                "Извлеките дорожку в M4A без изменения качества. Файл сохраняется в кэш приложения.",
                13f, AstraTheme.textSecondary(), false));
        AstraUi.primaryButton(context, audio, "Выбрать видео", () -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("video/*");
            try {
                startActivityForResult(intent, REQUEST_VIDEO);
            } catch (Throwable t) {
                Toast.makeText(context, "Нет файлового менеджера", Toast.LENGTH_SHORT).show();
            }
        });
        content.addView(audio);

        AstraUi.sectionHeader(context, content, "GIF: план оптимизации");
        LinearLayout gif = AstraUi.card(context);
        gif.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        EditText width = numberField(context, "Ширина", "480");
        EditText height = numberField(context, "Высота", "480");
        EditText budget = numberField(context, "Бюджет, КБ", "2048");
        EditText frames = numberField(context, "Кадров", "60");
        gif.addView(width);
        gif.addView(height);
        gif.addView(budget);
        gif.addView(frames);
        TextView planResult = AstraUi.text(context, "", 13f, AstraTheme.accent(), false);
        AstraUi.primaryButton(context, gif, "Рассчитать", () -> {
            int[] plan = MediaPlanner.gifPlan(parse(width, 480), parse(height, 480),
                    parse(budget, 2048) * 1024L, parse(frames, 60));
            planResult.setText("fps: " + plan[0] + " · масштаб: " + plan[1]
                    + "% · цветов: " + plan[2]);
        });
        gif.addView(planResult);
        content.addView(gif);

        AstraUi.sectionHeader(context, content, "Субтитры");
        LinearLayout subs = AstraUi.card(context);
        subs.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        subs.addView(AstraUi.text(context,
                "Быстрый SRT из текста: предложения раскладываются по 4 секунды. "
                        + "Для точной синхронизации используйте транскрибацию с таймкодами.",
                13f, AstraTheme.textSecondary(), false));
        EditText subtitleText = new EditText(context);
        subtitleText.setHint("Текст для субтитров");
        subtitleText.setMinLines(3);
        subtitleText.setMaxLines(6);
        subtitleText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        subs.addView(subtitleText);
        TextView srtResult = AstraUi.text(context, "", 11f, AstraTheme.textSecondary(), false);
        srtResult.setTextIsSelectable(true);
        AstraUi.primaryButton(context, subs, "Сделать SRT", () -> {
            String srt = buildSrt(subtitleText.getText().toString());
            srtResult.setText(srt);
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                    context.getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("srt", srt));
            Toast.makeText(context, "SRT скопирован", Toast.LENGTH_SHORT).show();
        });
        subs.addView(srtResult);
        content.addView(subs);

        AstraUi.sectionHeader(context, content, "Озвучка (TTS)");
        LinearLayout speak = AstraUi.card(context);
        speak.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        ttsInput = new EditText(context);
        ttsInput.setHint("Текст для озвучивания");
        ttsInput.setMinLines(2);
        ttsInput.setMaxLines(4);
        ttsInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        speak.addView(ttsInput);
        AstraUi.primaryButton(context, speak, "Озвучить локально", this::speak);
        content.addView(speak);

        TextView note = AstraUi.text(context,
                "TTS использует системный движок Android (может требовать загрузки голоса). "
                        + "Клонирование голоса — hook: требуется локальная модель, каталог в «Моделях».",
                12f, AstraTheme.textSecondary(), false);
        note.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(20));
        content.addView(note);
    }

    private EditText numberField(Context context, String hint, String value) {
        EditText field = new EditText(context);
        field.setHint(hint);
        field.setText(value);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setTextSize(14f);
        return field;
    }

    private static int parse(EditText field, int def) {
        try {
            return Integer.parseInt(field.getText().toString().trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private void speak() {
        if (ttsInput == null) {
            return;
        }
        String text = ttsInput.getText().toString().trim();
        if (text.isEmpty()) {
            return;
        }
        String prepared = TextNormalizer.forSpeech(text, "ru");
        if (tts == null) {
            tts = new TextToSpeech(getParentActivity(), status -> {
                if (status == TextToSpeech.SUCCESS && tts != null) {
                    tts.setLanguage(new Locale("ru", "RU"));
                    tts.speak(prepared, TextToSpeech.QUEUE_FLUSH, null, "astragram");
                } else {
                    Toast.makeText(getParentActivity(), "TTS недоступен на устройстве",
                            Toast.LENGTH_LONG).show();
                }
            });
        } else {
            tts.speak(prepared, TextToSpeech.QUEUE_FLUSH, null, "astragram");
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode == REQUEST_VIDEO && resultCode == Activity.RESULT_OK
                && data != null && data.getData() != null) {
            extractAudio(data.getData());
        }
    }

    private void extractAudio(Uri uri) {
        final Context context = getParentActivity();
        Toast.makeText(context, "Извлекаем аудио…", Toast.LENGTH_SHORT).show();
        Utilities.globalQueue.postRunnable(() -> {
            String error = null;
            File output = null;
            try {
                output = new File(context.getCacheDir(),
                        "astra_audio_" + System.currentTimeMillis() + ".m4a");
                extractAudioInternal(context, uri, output);
            } catch (Throwable t) {
                FileLog.e(t);
                error = t.getMessage();
            }
            final String failure = error;
            final File file = output;
            AndroidUtilities.runOnUIThread(() -> {
                if (failure != null) {
                    Toast.makeText(context, "Не удалось: " + failure, Toast.LENGTH_LONG).show();
                    return;
                }
                AlertDialog.Builder builder = new AlertDialog.Builder(context);
                builder.setTitle("Аудио готово");
                builder.setMessage(file.getAbsolutePath());
                builder.setPositiveButton("Открыть", (dialog, which) -> openFile(file));
                builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                builder.show();
            });
        });
    }

    private void openFile(File file) {
        try {
            Uri uri = androidx.core.content.FileProvider.getUriForFile(getParentActivity(),
                    ApplicationLoader.getApplicationId() + ".provider", file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "audio/mp4");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getParentActivity().startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(getParentActivity(), "Нет приложения для аудио", Toast.LENGTH_SHORT).show();
        }
    }

    private static void extractAudioInternal(Context context, Uri uri, File output) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        extractor.setDataSource(context, uri, null);
        int audioTrack = -1;
        MediaFormat format = null;
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            MediaFormat trackFormat = extractor.getTrackFormat(i);
            String mime = trackFormat.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) {
                audioTrack = i;
                format = trackFormat;
                break;
            }
        }
        if (audioTrack < 0) {
            extractor.release();
            throw new IllegalStateException("В видео нет аудиодорожки");
        }
        extractor.selectTrack(audioTrack);
        MediaMuxer muxer = new MediaMuxer(output.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int trackIndex = muxer.addTrack(format);
        muxer.start();
        ByteBuffer buffer = ByteBuffer.allocateDirect(512 * 1024);
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        while (true) {
            int size = extractor.readSampleData(buffer, 0);
            if (size < 0) {
                break;
            }
            info.offset = 0;
            info.size = size;
            info.presentationTimeUs = extractor.getSampleTime();
            info.flags = 0;
            muxer.writeSampleData(trackIndex, buffer, info);
            extractor.advance();
        }
        muxer.stop();
        muxer.release();
        extractor.release();
    }

    private static String buildSrt(String text) {
        String[] sentences = text.split("(?<=[.!?])\\s+");
        StringBuilder sb = new StringBuilder();
        int index = 1;
        long start = 0;
        for (String sentence : sentences) {
            String clean = sentence.trim();
            if (clean.isEmpty()) {
                continue;
            }
            long end = start + 4000;
            sb.append(index++).append('\n');
            sb.append(formatTime(start)).append(" --> ").append(formatTime(end)).append('\n');
            sb.append(clean).append("\n\n");
            start = end;
        }
        return sb.toString();
    }

    private static String formatTime(long millis) {
        long hours = millis / 3600000;
        long minutes = (millis % 3600000) / 60000;
        long seconds = (millis % 60000) / 1000;
        long ms = millis % 1000;
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, ms);
    }
}
