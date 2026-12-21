package com.openheadtracker

import android.Manifest
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Bundle
import android.view.WindowManager
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.TextView
import android.widget.Button
import android.widget.CheckBox
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.io.IOException
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var ipInput: EditText
    private lateinit var portInput: EditText
    private lateinit var toggleButton: Button
    private lateinit var calibrateButton: Button
    private lateinit var invertYaw: CheckBox
    private lateinit var invertPitch: CheckBox
    private lateinit var invertRoll: CheckBox
    private lateinit var sendTranslations: CheckBox
    private lateinit var statusText: TextView
    private lateinit var poseText: TextView
    private lateinit var preferences: SharedPreferences
    private lateinit var poseProcessor: PoseProcessor
    private lateinit var faceDetector: FaceDetector

    private var udpSender: OpenTrackUdpSender? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var latestSample: FaceSample? = null
    private var tracking = false
    private var analyzing = false
    private var sessionId = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        previewView = findViewById(R.id.previewView)
        ipInput = findViewById(R.id.ipInput)
        portInput = findViewById(R.id.portInput)
        toggleButton = findViewById(R.id.toggleButton)
        calibrateButton = findViewById(R.id.calibrateButton)
        invertYaw = findViewById(R.id.invertYaw)
        invertPitch = findViewById(R.id.invertPitch)
        invertRoll = findViewById(R.id.invertRoll)
        sendTranslations = findViewById(R.id.sendTranslations)
        statusText = findViewById(R.id.statusText)
        poseText = findViewById(R.id.poseText)

        preferences = getSharedPreferences("openheadtracker", MODE_PRIVATE)
        ipInput.setText(preferences.getString("host", "192.168.1.100"))
        portInput.setText(preferences.getInt("port", 4242).toString())
        invertYaw.isChecked = preferences.getBoolean("invertYaw", false)
        invertPitch.isChecked = preferences.getBoolean("invertPitch", false)
        invertRoll.isChecked = preferences.getBoolean("invertRoll", false)
        sendTranslations.isChecked = preferences.getBoolean("sendTranslations", false)

        poseProcessor = PoseProcessor()
        faceDetector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .enableTracking()
                .build()
        )

        updatePoseProcessorSettings()
        toggleButton.setOnClickListener {
            if (tracking) {
                stopTracking()
            } else {
                startTracking()
            }
        }
        calibrateButton.setOnClickListener { calibrate() }

        val settingsListener = CompoundButton.OnCheckedChangeListener { _, _ ->
            updatePoseProcessorSettings()
            saveSettings()
        }
        invertYaw.setOnCheckedChangeListener(settingsListener)
        invertPitch.setOnCheckedChangeListener(settingsListener)
        invertRoll.setOnCheckedChangeListener(settingsListener)
        sendTranslations.setOnCheckedChangeListener(settingsListener)
    }

    private fun startTracking() {
        val host = ipInput.text.toString().trim()
        val portValue = portInput.text.toString().trim()
        if (!OpenTrackUdpSender.isValidIpv4(host)) {
            statusText.text = "Entre une IPv4 valide pour le PC Linux"
            return
        }
        val port = portValue.toIntOrNull()
        if (port == null || port !in 1..65535) {
            statusText.text = "Entre un port UDP entre 1 et 65535"
            return
        }
        saveSettings()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA),
                CAMERA_PERMISSION_REQUEST
            )
            statusText.text = "Autorisation caméra requise"
            return
        }
        beginTracking(host, port)
    }

    private fun beginTracking(host: String, port: Int) {
        try {
            val sender = OpenTrackUdpSender()
            sender.setErrorListener { message -> showError(message) }
            sender.start(host, port)
            udpSender = sender
        } catch (e: Exception) {
            statusText.text = "Connexion UDP impossible : ${e.message}"
            return
        }

        sessionId += 1
        tracking = true
        latestSample = null
        poseProcessor.reset()
        updatePoseProcessorSettings()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        toggleButton.setText(R.string.stop)
        calibrateButton.isEnabled = true
        statusText.text = "Démarrage de la caméra…"
        startCamera()
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider
                if (!tracking) {
                    return@addListener
                }
                val preview = Preview.Builder().build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                val analysis = ImageAnalysis.Builder()
                    .setTargetResolution(android.util.Size(640, 480))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(
                    ContextCompat.getMainExecutor(this),
                    ImageAnalysis.Analyzer { imageProxy -> analyzeFrame(imageProxy) }
                )
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
                statusText.text = "En attente du visage…"
            } catch (e: Exception) {
                showError("Caméra indisponible : ${e.message}")
                stopTracking()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @OptIn(ExperimentalGetImage::class)
    private fun analyzeFrame(imageProxy: ImageProxy) {
        if (!tracking || analyzing) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        analyzing = true
        val currentSession = sessionId
        val inputImage = InputImage.fromMediaImage(
            mediaImage,
            imageProxy.imageInfo.rotationDegrees
        )
        faceDetector.process(inputImage)
            .addOnSuccessListener { faces ->
                if (!tracking || currentSession != sessionId) {
                    return@addOnSuccessListener
                }
                if (faces.isEmpty()) {
                    statusText.text = "Aucun visage détecté"
                    return@addOnSuccessListener
                }
                val face = largestFace(faces)
                val bounds = face.boundingBox
                val sample = FaceSample(
                    bounds.exactCenterX().toDouble(),
                    bounds.exactCenterY().toDouble(),
                    bounds.width().toDouble(),
                    face.headEulerAngleY.toDouble(),
                    face.headEulerAngleX.toDouble(),
                    face.headEulerAngleZ.toDouble()
                )
                latestSample = sample
                val pose = poseProcessor.update(sample)
                udpSender?.send(pose)
                statusText.text = "Suivi actif"
                updatePoseText(pose)
            }
            .addOnFailureListener { error ->
                if (tracking && currentSession == sessionId) {
                    statusText.text = "Erreur de détection : ${error.message}"
                }
            }
            .addOnCompleteListener {
                analyzing = false
                imageProxy.close()
            }
    }

    private fun largestFace(faces: List<Face>): Face {
        var largest = faces[0]
        var largestArea = area(largest.boundingBox)
        for (face in faces) {
            val candidateArea = area(face.boundingBox)
            if (candidateArea > largestArea) {
                largest = face
                largestArea = candidateArea
            }
        }
        return largest
    }

    private fun area(rect: Rect): Long {
        return rect.width().toLong() * rect.height()
    }

    private fun calibrate() {
        if (!tracking) {
            return
        }
        val sample = latestSample
        if (sample == null) {
            statusText.text = "Aucun visage à calibrer"
            return
        }
        poseProcessor.calibrate(sample)
        statusText.text = "Position de référence enregistrée"
    }

    private fun updatePoseText(pose: HeadPose) {
        var text = String.format(
            Locale.getDefault(),
            "Yaw %.1f°  Pitch %.1f°  Roll %.1f°",
            pose.yaw,
            pose.pitch,
            pose.roll
        )
        if (sendTranslations.isChecked) {
            text += String.format(
                Locale.getDefault(),
                "\nX %.1f cm  Y %.1f cm  Z %.1f cm",
                pose.x,
                pose.y,
                pose.z
            )
        }
        poseText.text = text
    }

    private fun updatePoseProcessorSettings() {
        poseProcessor.invertYaw = invertYaw.isChecked
        poseProcessor.invertPitch = invertPitch.isChecked
        poseProcessor.invertRoll = invertRoll.isChecked
        poseProcessor.sendTranslations = sendTranslations.isChecked
    }

    private fun saveSettings() {
        preferences.edit()
            .putString("host", ipInput.text.toString().trim())
            .putInt("port", parsePort(preferences.getInt("port", 4242)))
            .putBoolean("invertYaw", invertYaw.isChecked)
            .putBoolean("invertPitch", invertPitch.isChecked)
            .putBoolean("invertRoll", invertRoll.isChecked)
            .putBoolean("sendTranslations", sendTranslations.isChecked)
            .apply()
    }

    private fun parsePort(fallback: Int): Int {
        return portInput.text.toString().trim().toIntOrNull()
            ?.takeIf { it in 1..65535 }
            ?: fallback
    }

    private fun stopTracking() {
        sessionId += 1
        tracking = false
        cameraProvider?.unbindAll()
        udpSender?.close()
        udpSender = null
        latestSample = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        toggleButton.setText(R.string.start)
        calibrateButton.isEnabled = false
        statusText.setText(R.string.status_stopped)
        poseText.text = ""
    }

    private fun showError(message: String) {
        runOnUiThread {
            if (!isDestroyed) {
                statusText.text = message
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startTracking()
            } else {
                statusText.text = "Autorisation caméra refusée"
            }
        }
    }

    override fun onStop() {
        if (tracking) {
            stopTracking()
        }
        super.onStop()
    }

    override fun onDestroy() {
        stopTracking()
        faceDetector.close()
        super.onDestroy()
    }

    companion object {
        private const val CAMERA_PERMISSION_REQUEST = 1001
    }
}
