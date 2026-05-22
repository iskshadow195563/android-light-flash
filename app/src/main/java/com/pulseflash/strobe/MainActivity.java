package com.pulseflash.strobe;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int REQUEST_CAMERA_PERMISSION = 1701;
    private static final String PREFS = "pulse_flash_settings";
    private static final String KEY_FREQUENCY = "frequency_hz";
    private static final String KEY_DUTY = "duty_percent";
    private static final String KEY_KEEP_AWAKE = "keep_awake";
    private static final String KEY_SOURCE = "source_mode";
    private static final int MIN_FREQUENCY = 1;
    private static final int MAX_FREQUENCY = 20;
    private static final int MIN_DUTY = 20;
    private static final int MAX_DUTY = 80;
    private static final int SOURCE_TORCH = 0;
    private static final int SOURCE_SCREEN = 1;
    private static final int SOURCE_BOTH = 2;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private CameraManager cameraManager;
    private HandlerThread strobeThread;
    private Handler strobeHandler;
    private SharedPreferences preferences;

    private TextView statusTitle;
    private TextView statusDetail;
    private TextView frequencyValue;
    private TextView dutyValue;
    private TextView toggleButton;
    private TextView modeLabel;
    private Button permissionButton;
    private Button steadyButton;
    private Button presetSoft;
    private Button presetSignal;
    private Button presetBurst;
    private Button sourceTorch;
    private Button sourceScreen;
    private Button sourceBoth;
    private SeekBar frequencySeek;
    private SeekBar dutySeek;
    private Switch keepAwakeSwitch;
    private View screenFlashView;

    private String torchCameraId;
    private volatile boolean strobeRunning;
    private volatile boolean torchOn;
    private volatile boolean torchTemporarilyUnavailable;
    private int sourceMode = SOURCE_TORCH;
    private int frequencyHz = 8;
    private int dutyPercent = 50;
    private String lastError;

    private final CameraManager.TorchCallback torchCallback = new CameraManager.TorchCallback() {
        @Override
        public void onTorchModeUnavailable(String cameraId) {
            if (cameraId.equals(torchCameraId)) {
                torchTemporarilyUnavailable = true;
                torchOn = false;
                updateUi();
            }
        }

        @Override
        public void onTorchModeChanged(String cameraId, boolean enabled) {
            if (cameraId.equals(torchCameraId)) {
                torchTemporarilyUnavailable = false;
                torchOn = enabled;
                updateUi();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        frequencyHz = preferences.getInt(KEY_FREQUENCY, frequencyHz);
        dutyPercent = preferences.getInt(KEY_DUTY, dutyPercent);
        sourceMode = preferences.getInt(KEY_SOURCE, sourceMode);

        configureSystemBars();
        setContentView(R.layout.activity_main);
        bindViews();
        configureControls();
        refreshTorchCamera();
        updateUi();
    }

    @Override
    protected void onStart() {
        super.onStart();
        refreshTorchCamera();
        if (cameraManager != null) {
            cameraManager.registerTorchCallback(torchCallback, mainHandler);
        }
        updateUi();
    }

    @Override
    protected void onStop() {
        stopStrobe();
        turnTorch(false);
        if (cameraManager != null) {
            cameraManager.unregisterTorchCallback(torchCallback);
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (strobeThread != null) {
            strobeThread.quitSafely();
            strobeThread = null;
            strobeHandler = null;
        }
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CAMERA_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                lastError = null;
                refreshTorchCamera();
            } else {
                lastError = getString(R.string.status_permission_denied_detail);
            }
            updateUi();
        }
    }

    private void bindViews() {
        statusTitle = findViewById(R.id.statusTitle);
        statusDetail = findViewById(R.id.statusDetail);
        frequencyValue = findViewById(R.id.frequencyValue);
        dutyValue = findViewById(R.id.dutyValue);
        toggleButton = findViewById(R.id.toggleButton);
        modeLabel = findViewById(R.id.modeLabel);
        permissionButton = findViewById(R.id.permissionButton);
        steadyButton = findViewById(R.id.steadyButton);
        presetSoft = findViewById(R.id.presetSoft);
        presetSignal = findViewById(R.id.presetSignal);
        presetBurst = findViewById(R.id.presetBurst);
        sourceTorch = findViewById(R.id.sourceTorch);
        sourceScreen = findViewById(R.id.sourceScreen);
        sourceBoth = findViewById(R.id.sourceBoth);
        frequencySeek = findViewById(R.id.frequencySeek);
        dutySeek = findViewById(R.id.dutySeek);
        keepAwakeSwitch = findViewById(R.id.keepAwakeSwitch);
        screenFlashView = findViewById(R.id.screenFlashView);
    }

    private void configureControls() {
        frequencyHz = clamp(frequencyHz, MIN_FREQUENCY, MAX_FREQUENCY);
        dutyPercent = clamp(dutyPercent, MIN_DUTY, MAX_DUTY);
        sourceMode = clamp(sourceMode, SOURCE_TORCH, SOURCE_BOTH);
        frequencySeek.setMax(MAX_FREQUENCY - MIN_FREQUENCY);
        frequencySeek.setProgress(frequencyHz - MIN_FREQUENCY);
        dutySeek.setMax(MAX_DUTY - MIN_DUTY);
        dutySeek.setProgress(dutyPercent - MIN_DUTY);
        keepAwakeSwitch.setChecked(preferences.getBoolean(KEY_KEEP_AWAKE, true));
        screenFlashView.setOnClickListener(view -> stopStrobe());

        toggleButton.setOnClickListener(view -> {
            if (strobeRunning) {
                stopStrobe();
            } else {
                startStrobe();
            }
        });
        permissionButton.setOnClickListener(view -> requestCameraPermission());
        steadyButton.setOnClickListener(view -> toggleSteadyTorch());
        presetSoft.setOnClickListener(view -> applyPreset(3, 45));
        presetSignal.setOnClickListener(view -> applyPreset(8, 50));
        presetBurst.setOnClickListener(view -> applyPreset(15, 55));
        sourceTorch.setOnClickListener(view -> applySourceMode(SOURCE_TORCH));
        sourceScreen.setOnClickListener(view -> applySourceMode(SOURCE_SCREEN));
        sourceBoth.setOnClickListener(view -> applySourceMode(SOURCE_BOTH));
        keepAwakeSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            preferences.edit().putBoolean(KEY_KEEP_AWAKE, isChecked).apply();
            updateKeepScreenOn();
        });

        frequencySeek.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                frequencyHz = MIN_FREQUENCY + progress;
                preferences.edit().putInt(KEY_FREQUENCY, frequencyHz).apply();
                updateUi();
            }
        });
        dutySeek.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                dutyPercent = MIN_DUTY + progress;
                preferences.edit().putInt(KEY_DUTY, dutyPercent).apply();
                updateUi();
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void configureSystemBars() {
        Window window = getWindow();
        window.setStatusBarColor(getColorCompat(R.color.app_background));
        window.setNavigationBarColor(getColorCompat(R.color.app_background));
        int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        window.getDecorView().setSystemUiVisibility(flags);
    }

    private void requestCameraPermission() {
        if (!hasCameraPermission()) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA_PERMISSION);
        }
    }

    private boolean hasCameraPermission() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    private void refreshTorchCamera() {
        torchCameraId = findBestTorchCamera();
        torchTemporarilyUnavailable = false;
    }

    private String findBestTorchCamera() {
        if (cameraManager == null) {
            return null;
        }

        String fallback = null;
        try {
            for (String cameraId : cameraManager.getCameraIdList()) {
                CameraCharacteristics characteristics = cameraManager.getCameraCharacteristics(cameraId);
                Boolean flashAvailable = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (!Boolean.TRUE.equals(flashAvailable)) {
                    continue;
                }

                Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);
                if (fallback == null) {
                    fallback = cameraId;
                }
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    return cameraId;
                }
            }
        } catch (CameraAccessException | RuntimeException exception) {
            lastError = getString(R.string.status_camera_error_detail, exception.getLocalizedMessage());
        }
        return fallback;
    }

    private void startStrobe() {
        if (usesTorch() && !hasCameraPermission()) {
            requestCameraPermission();
            return;
        }
        if (usesTorch() && torchCameraId == null) {
            lastError = getString(R.string.status_no_flash_detail);
            updateUi();
            return;
        }
        if (usesTorch() && torchTemporarilyUnavailable) {
            lastError = getString(R.string.status_unavailable_detail);
            updateUi();
            return;
        }

        ensureStrobeThread();
        lastError = null;
        strobeRunning = true;
        updateKeepScreenOn();
        updateScreenBrightness();
        updateUi();
        strobeHandler.removeCallbacksAndMessages(null);
        strobeHandler.post(() -> runStrobeStep(true));
    }

    private void stopStrobe() {
        strobeRunning = false;
        if (strobeHandler != null) {
            strobeHandler.removeCallbacksAndMessages(null);
        }
        turnTorch(false);
        setScreenFlash(false);
        updateKeepScreenOn();
        updateScreenBrightness();
        updateUi();
    }

    private void toggleSteadyTorch() {
        if (!hasCameraPermission()) {
            requestCameraPermission();
            return;
        }
        if (torchCameraId == null) {
            lastError = getString(R.string.status_no_flash_detail);
            updateUi();
            return;
        }
        if (strobeRunning) {
            stopStrobe();
        }
        turnTorch(!torchOn);
        updateUi();
    }

    private void runStrobeStep(boolean turnOn) {
        if (!strobeRunning) {
            return;
        }

        boolean changed = true;
        if (usesTorch()) {
            changed = turnTorch(turnOn);
        }
        if (usesScreen()) {
            mainHandler.post(() -> setScreenFlash(turnOn));
        }
        if (!changed && strobeRunning) {
            mainHandler.post(() -> {
                strobeRunning = false;
                setScreenFlash(false);
                updateKeepScreenOn();
                updateScreenBrightness();
                updateUi();
            });
            return;
        }

        long delayMs = turnOn ? getOnDurationMs() : getOffDurationMs();
        strobeHandler.postDelayed(() -> runStrobeStep(!turnOn), delayMs);
    }

    private boolean turnTorch(boolean enabled) {
        if (cameraManager == null || torchCameraId == null || !hasCameraPermission()) {
            return false;
        }
        try {
            cameraManager.setTorchMode(torchCameraId, enabled);
            torchOn = enabled;
            return true;
        } catch (CameraAccessException | SecurityException | IllegalArgumentException exception) {
            lastError = getString(R.string.status_camera_error_detail, exception.getLocalizedMessage());
            torchOn = false;
            return false;
        } catch (RuntimeException exception) {
            lastError = getString(R.string.status_camera_error_detail, exception.getLocalizedMessage());
            torchOn = false;
            return false;
        } finally {
            mainHandler.post(this::updateUi);
        }
    }

    private void ensureStrobeThread() {
        if (strobeThread == null) {
            strobeThread = new HandlerThread("PulseFlashStrobe");
            strobeThread.start();
            strobeHandler = new Handler(strobeThread.getLooper());
        }
    }

    private long getOnDurationMs() {
        long period = Math.max(50L, Math.round(1000.0 / frequencyHz));
        return Math.max(10L, Math.round(period * (dutyPercent / 100.0)));
    }

    private long getOffDurationMs() {
        long period = Math.max(50L, Math.round(1000.0 / frequencyHz));
        return Math.max(10L, period - getOnDurationMs());
    }

    private void applyPreset(int frequency, int duty) {
        frequencyHz = clamp(frequency, MIN_FREQUENCY, MAX_FREQUENCY);
        dutyPercent = clamp(duty, MIN_DUTY, MAX_DUTY);
        frequencySeek.setProgress(frequencyHz - MIN_FREQUENCY);
        dutySeek.setProgress(dutyPercent - MIN_DUTY);
        preferences.edit()
                .putInt(KEY_FREQUENCY, frequencyHz)
                .putInt(KEY_DUTY, dutyPercent)
                .apply();
        updateUi();
    }

    private void applySourceMode(int mode) {
        sourceMode = clamp(mode, SOURCE_TORCH, SOURCE_BOTH);
        preferences.edit().putInt(KEY_SOURCE, sourceMode).apply();
        if (strobeRunning) {
            stopStrobe();
        }
        setScreenFlash(false);
        updateScreenBrightness();
        updateUi();
    }

    private void updateUi() {
        if (statusTitle == null) {
            return;
        }

        frequencyValue.setText(getString(R.string.frequency_value, frequencyHz));
        dutyValue.setText(getString(R.string.duty_value, dutyPercent));
        modeLabel.setText(getString(R.string.mode_value, getModeName(), getSourceName()));

        boolean permissionGranted = hasCameraPermission();
        boolean hasFlash = torchCameraId != null;
        boolean torchReady = permissionGranted && hasFlash && !torchTemporarilyUnavailable;
        boolean controlsEnabled = usesScreen() || (usesTorch() && torchReady);

        permissionButton.setVisibility(usesTorch() && !permissionGranted ? View.VISIBLE : View.GONE);
        toggleButton.setEnabled(controlsEnabled);
        steadyButton.setEnabled(torchReady);
        frequencySeek.setEnabled(controlsEnabled);
        dutySeek.setEnabled(controlsEnabled);
        presetSoft.setEnabled(controlsEnabled);
        presetSignal.setEnabled(controlsEnabled);
        presetBurst.setEnabled(controlsEnabled);
        sourceTorch.setEnabled(!strobeRunning);
        sourceScreen.setEnabled(!strobeRunning);
        sourceBoth.setEnabled(!strobeRunning);

        if (usesTorch() && !permissionGranted) {
            statusTitle.setText(R.string.status_permission_title);
            statusDetail.setText(R.string.status_permission_detail);
        } else if (usesTorch() && !hasFlash) {
            statusTitle.setText(R.string.status_no_flash_title);
            statusDetail.setText(lastError == null ? getString(R.string.status_no_flash_detail) : lastError);
        } else if (usesTorch() && torchTemporarilyUnavailable) {
            statusTitle.setText(R.string.status_unavailable_title);
            statusDetail.setText(R.string.status_unavailable_detail);
        } else if (strobeRunning) {
            statusTitle.setText(R.string.status_running_title);
            statusDetail.setText(getString(R.string.status_running_detail, frequencyHz, dutyPercent, getSourceName()));
        } else if (torchOn) {
            statusTitle.setText(R.string.status_steady_title);
            statusDetail.setText(R.string.status_steady_detail);
        } else {
            statusTitle.setText(R.string.status_ready_title);
            int readyText = sourceMode == SOURCE_SCREEN ? R.string.status_screen_ready_detail : R.string.status_ready_detail;
            statusDetail.setText(lastError == null ? getString(readyText) : lastError);
        }

        toggleButton.setText(strobeRunning ? R.string.action_stop : R.string.action_start);
        toggleButton.setBackgroundResource(strobeRunning ? R.drawable.bg_toggle_on : R.drawable.bg_toggle_off);
        toggleButton.setTextColor(strobeRunning ? Color.WHITE : getColorCompat(R.color.primary));
        steadyButton.setText(torchOn && !strobeRunning ? R.string.action_steady_off : R.string.action_steady_on);
        stylePresetButtons();
        styleSourceButtons();
    }

    private void stylePresetButtons() {
        stylePresetButton(presetSoft, frequencyHz == 3);
        stylePresetButton(presetSignal, frequencyHz == 8);
        stylePresetButton(presetBurst, frequencyHz == 15);
    }

    private void stylePresetButton(Button button, boolean selected) {
        button.setBackgroundResource(selected ? R.drawable.bg_chip_selected : R.drawable.bg_chip);
        button.setTextColor(getColorCompat(selected ? R.color.on_primary : R.color.primary));
    }

    private void styleSourceButtons() {
        stylePresetButton(sourceTorch, sourceMode == SOURCE_TORCH);
        stylePresetButton(sourceScreen, sourceMode == SOURCE_SCREEN);
        stylePresetButton(sourceBoth, sourceMode == SOURCE_BOTH);
    }

    private String getModeName() {
        if (frequencyHz <= 4) {
            return getString(R.string.mode_soft);
        }
        if (frequencyHz <= 11) {
            return getString(R.string.mode_signal);
        }
        return getString(R.string.mode_burst);
    }

    private String getSourceName() {
        if (sourceMode == SOURCE_SCREEN) {
            return getString(R.string.source_screen);
        }
        if (sourceMode == SOURCE_BOTH) {
            return getString(R.string.source_both);
        }
        return getString(R.string.source_torch);
    }

    private boolean usesTorch() {
        return sourceMode == SOURCE_TORCH || sourceMode == SOURCE_BOTH;
    }

    private boolean usesScreen() {
        return sourceMode == SOURCE_SCREEN || sourceMode == SOURCE_BOTH;
    }

    private void setScreenFlash(boolean bright) {
        if (screenFlashView == null) {
            return;
        }
        if (strobeRunning && usesScreen()) {
            screenFlashView.setVisibility(View.VISIBLE);
            screenFlashView.setBackgroundColor(bright ? Color.WHITE : Color.BLACK);
        } else {
            screenFlashView.setVisibility(View.GONE);
        }
    }

    private void updateKeepScreenOn() {
        boolean keepAwake = keepAwakeSwitch != null && keepAwakeSwitch.isChecked() && (strobeRunning || torchOn);
        Window window = getWindow();
        if (keepAwake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void updateScreenBrightness() {
        Window window = getWindow();
        WindowManager.LayoutParams params = window.getAttributes();
        params.screenBrightness = strobeRunning && usesScreen() ? 1.0f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        window.setAttributes(params);
    }

    private int getColorCompat(int colorRes) {
        return getColor(colorRes);
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private abstract static class SimpleSeekListener implements SeekBar.OnSeekBarChangeListener {
        @Override
        public void onStartTrackingTouch(SeekBar seekBar) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar seekBar) {
        }
    }
}
