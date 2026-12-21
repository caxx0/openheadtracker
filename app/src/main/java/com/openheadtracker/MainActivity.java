package com.openheadtracker;

import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.media.Image;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;

public class MainActivity extends AppCompatActivity {
    private static final int CAMERA_PERMISSION_REQUEST = 1001;

    private PreviewView previewView;
    private EditText ipInput;
    private EditText portInput;
    private Button toggleButton;
    private Button calibrateButton;
    private CheckBox invertYaw;
    private CheckBox invertPitch;
    private CheckBox invertRoll;
    private CheckBox sendTranslations;
    private TextView statusText;
    private TextView poseText;

    private SharedPreferences preferences;
    private PoseProcessor poseProcessor;
    private FaceDetector faceDetector;
    private OpenTrackUdpSender udpSender;
    private ProcessCameraProvider cameraProvider;
    private FaceSample latestSample;
    private boolean tracking;
    private boolean analyzing;
    private int sessionId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        previewView = findViewById(R.id.previewView);
        ipInput = findViewById(R.id.ipInput);
        portInput = findViewById(R.id.portInput);
        toggleButton = findViewById(R.id.toggleButton);
        calibrateButton = findViewById(R.id.calibrateButton);
        invertYaw = findViewById(R.id.invertYaw);
        invertPitch = findViewById(R.id.invertPitch);
        invertRoll = findViewById(R.id.invertRoll);
        sendTranslations = findViewById(R.id.sendTranslations);
        statusText = findViewById(R.id.statusText);
        poseText = findViewById(R.id.poseText);

        preferences = getSharedPreferences("openheadtracker", MODE_PRIVATE);
        ipInput.setText(preferences.getString("host", "192.168.1.100"));
        portInput.setText(String.valueOf(preferences.getInt("port", 4242)));
        invertYaw.setChecked(preferences.getBoolean("invertYaw", false));
        invertPitch.setChecked(preferences.getBoolean("invertPitch", false));
        invertRoll.setChecked(preferences.getBoolean("invertRoll", false));
        sendTranslations.setChecked(preferences.getBoolean("sendTranslations", false));

        poseProcessor = new PoseProcessor();
        faceDetector = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .enableTracking()
                .build());

        updatePoseProcessorSettings();
        toggleButton.setOnClickListener(view -> {
            if (tracking) {
                stopTracking();
            } else {
                startTracking();
            }
        });
        calibrateButton.setOnClickListener(view -> calibrate());

        invertYaw.setOnCheckedChangeListener((button, checked) -> {
            updatePoseProcessorSettings();
            saveSettings();
        });
        invertPitch.setOnCheckedChangeListener((button, checked) -> {
            updatePoseProcessorSettings();
            saveSettings();
        });
        invertRoll.setOnCheckedChangeListener((button, checked) -> {
            updatePoseProcessorSettings();
            saveSettings();
        });
        sendTranslations.setOnCheckedChangeListener((button, checked) -> {
            updatePoseProcessorSettings();
            saveSettings();
        });
    }

    private void startTracking() {
        String host = ipInput.getText().toString().trim();
        String portValue = portInput.getText().toString().trim();
        if (!OpenTrackUdpSender.isValidIpv4(host)) {
            statusText.setText("Entre une IPv4 valide pour le PC Linux");
            return;
        }
        final int port;
        try {
            port = Integer.parseInt(portValue);
            if (port < 1 || port > 65535) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            statusText.setText("Entre un port UDP entre 1 et 65535");
            return;
        }
        saveSettings();

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION_REQUEST);
            statusText.setText("Autorisation caméra requise");
            return;
        }
        beginTracking(host, port);
    }

    private void beginTracking(String host, int port) {
        try {
            udpSender = new OpenTrackUdpSender();
            udpSender.setErrorListener(this::showError);
            udpSender.start(host, port);
        } catch (IOException | IllegalArgumentException e) {
            statusText.setText("Connexion UDP impossible : " + e.getMessage());
            return;
        }

        sessionId++;
        tracking = true;
        latestSample = null;
        poseProcessor.reset();
        updatePoseProcessorSettings();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        toggleButton.setText(R.string.stop);
        calibrateButton.setEnabled(true);
        statusText.setText("Démarrage de la caméra…");
        startCamera();
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                if (!tracking) {
                    return;
                }
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setTargetResolution(new android.util.Size(640, 480))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();
                analysis.setAnalyzer(ContextCompat.getMainExecutor(this), this::analyzeFrame);
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis);
                statusText.setText("En attente du visage…");
            } catch (ExecutionException | InterruptedException | RuntimeException e) {
                showError("Caméra indisponible : " + e.getMessage());
                stopTracking();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private void analyzeFrame(ImageProxy imageProxy) {
        if (!tracking || analyzing) {
            imageProxy.close();
            return;
        }
        Image mediaImage = imageProxy.getImage();
        if (mediaImage == null) {
            imageProxy.close();
            return;
        }

        analyzing = true;
        final int currentSession = sessionId;
        InputImage inputImage = InputImage.fromMediaImage(mediaImage,
                imageProxy.getImageInfo().getRotationDegrees());
        faceDetector.process(inputImage)
                .addOnSuccessListener(faces -> {
                    if (!tracking || currentSession != sessionId) {
                        return;
                    }
                    if (faces.isEmpty()) {
                        statusText.setText("Aucun visage détecté");
                        return;
                    }
                    Face face = largestFace(faces);
                    Rect bounds = face.getBoundingBox();
                    FaceSample sample = new FaceSample(
                            bounds.exactCenterX(),
                            bounds.exactCenterY(),
                            bounds.width(),
                            face.getHeadEulerAngleY(),
                            face.getHeadEulerAngleX(),
                            face.getHeadEulerAngleZ());
                    latestSample = sample;
                    HeadPose pose = poseProcessor.update(sample);
                    if (udpSender != null) {
                        udpSender.send(pose);
                    }
                    statusText.setText("Suivi actif");
                    updatePoseText(pose);
                })
                .addOnFailureListener(error -> {
                    if (tracking && currentSession == sessionId) {
                        statusText.setText("Erreur de détection : " + error.getMessage());
                    }
                })
                .addOnCompleteListener(task -> {
                    analyzing = false;
                    imageProxy.close();
                });
    }

    private Face largestFace(List<Face> faces) {
        Face largest = faces.get(0);
        long largestArea = area(largest.getBoundingBox());
        for (Face face : faces) {
            long candidateArea = area(face.getBoundingBox());
            if (candidateArea > largestArea) {
                largest = face;
                largestArea = candidateArea;
            }
        }
        return largest;
    }

    private long area(Rect rect) {
        return (long) rect.width() * rect.height();
    }

    private void calibrate() {
        if (!tracking) {
            return;
        }
        if (latestSample == null) {
            statusText.setText("Aucun visage à calibrer");
            return;
        }
        poseProcessor.calibrate(latestSample);
        statusText.setText("Position de référence enregistrée");
    }

    private void updatePoseText(HeadPose pose) {
        String rotations = String.format(Locale.getDefault(),
                "Yaw %.1f°  Pitch %.1f°  Roll %.1f°",
                pose.getYaw(), pose.getPitch(), pose.getRoll());
        if (sendTranslations.isChecked()) {
            rotations += String.format(Locale.getDefault(),
                    "\nX %.1f cm  Y %.1f cm  Z %.1f cm",
                    pose.getX(), pose.getY(), pose.getZ());
        }
        poseText.setText(rotations);
    }

    private void updatePoseProcessorSettings() {
        poseProcessor.setInvertYaw(invertYaw.isChecked());
        poseProcessor.setInvertPitch(invertPitch.isChecked());
        poseProcessor.setInvertRoll(invertRoll.isChecked());
        poseProcessor.setSendTranslations(sendTranslations.isChecked());
    }

    private void saveSettings() {
        preferences.edit()
                .putString("host", ipInput.getText().toString().trim())
                .putInt("port", parsePort(preferences.getInt("port", 4242)))
                .putBoolean("invertYaw", invertYaw.isChecked())
                .putBoolean("invertPitch", invertPitch.isChecked())
                .putBoolean("invertRoll", invertRoll.isChecked())
                .putBoolean("sendTranslations", sendTranslations.isChecked())
                .apply();
    }

    private int parsePort(int fallback) {
        try {
            int port = Integer.parseInt(portInput.getText().toString().trim());
            return port >= 1 && port <= 65535 ? port : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void stopTracking() {
        sessionId++;
        tracking = false;
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        if (udpSender != null) {
            udpSender.close();
            udpSender = null;
        }
        latestSample = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        toggleButton.setText(R.string.start);
        calibrateButton.setEnabled(false);
        statusText.setText(R.string.status_stopped);
        poseText.setText("");
    }

    private void showError(String message) {
        runOnUiThread(() -> {
            if (!isDestroyed()) {
                statusText.setText(message);
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startTracking();
            } else {
                statusText.setText("Autorisation caméra refusée");
            }
        }
    }

    @Override
    protected void onStop() {
        if (tracking) {
            stopTracking();
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        stopTracking();
        faceDetector.close();
        super.onDestroy();
    }
}
