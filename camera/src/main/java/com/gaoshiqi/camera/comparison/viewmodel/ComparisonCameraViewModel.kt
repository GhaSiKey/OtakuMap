package com.gaoshiqi.camera.comparison.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.annotation.MainThread
import androidx.annotation.StringRes
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gaoshiqi.camera.ComparisonPhotoResult
import com.gaoshiqi.camera.R
import com.gaoshiqi.camera.comparison.ComparisonImages
import com.gaoshiqi.camera.util.BitmapComposer
import com.gaoshiqi.camera.util.PhotoManager
import com.gaoshiqi.camera.util.PolaroidMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

/** All intents and state transitions run on the main thread. Decoding, drawing and JPEG IO do not. */
class ComparisonCameraViewModel(
    context: Context,
    private val referenceImageUrl: String,
    pointName: String,
    subjectName: String,
    private val subjectCover: String,
    episode: String?,
    lat: Double,
    lng: Double,
    private val savePhotos: suspend (Bitmap, Bitmap) -> ComparisonPhotoResult =
        PhotoManager(context.applicationContext)::saveComparison
) : ViewModel() {
    private val resources = context.applicationContext.resources
    private val images = ComparisonImages(context.applicationContext)
    private val metadata = PolaroidMetadata(pointName, subjectName, episode, lat, lng)
    private val _uiState = MutableStateFlow(
        ComparisonCameraUiState(
            referenceImageUrl = referenceImageUrl, pointName = pointName, subjectName = subjectName,
            subjectCover = subjectCover, episode = episode, lat = lat, lng = lng
        )
    )
    val uiState: StateFlow<ComparisonCameraUiState> = _uiState.asStateFlow()
    private var previewView: WeakReference<PreviewView>? = null
    private var referenceJob: Job? = null
    private var composeJob: Job? = null
    private var pendingGalleryUri: Uri? = null
    private var closeDelivered = false

    /** A terminal result is delivered once even when Compose leaves and re-enters the tree. */
    @MainThread
    internal fun consumeClose(): Boolean {
        if (!_uiState.value.shouldClose || closeDelivered) return false
        closeDelivered = true
        return true
    }

    init {
        loadReferenceImage(retry = false)
    }

    @MainThread
    fun handleIntent(intent: ComparisonCameraIntent) {
        val state = _uiState.value
        if (state.shouldClose || state.captureState is CaptureState.Saving) return
        val acceptsInput = state.screenState is ComparisonScreenState.Camera && !state.isComposing
        when (intent) {
            ComparisonCameraIntent.NavigateBack -> {
                if (state.screenState is ComparisonScreenState.PhotoPreview) {
                    retakePhoto()
                } else {
                    pendingGalleryUri = null
                    referenceJob?.cancel()
                    composeJob?.cancel()
                    _uiState.update {
                        it.copy(
                            shouldClose = true,
                            switchFrame = null,
                            previewReady = false,
                            captureState = CaptureState.Idle,
                            referenceState = ReferenceImageState.Loading
                        )
                    }
                }
            }
            ComparisonCameraIntent.ConfirmPhoto -> {
                val preview = state.screenState as? ComparisonScreenState.PhotoPreview ?: return
                confirmPhoto(preview)
            }
            ComparisonCameraIntent.RetakePhoto -> {
                if (state.screenState is ComparisonScreenState.PhotoPreview) retakePhoto()
            }
            ComparisonCameraIntent.RetryLoadReference -> {
                if (state.referenceState is ReferenceImageState.Error) loadReferenceImage(retry = true)
            }
            ComparisonCameraIntent.TakePhoto -> if (state.canTakePhoto) composePhoto(null)
            is ComparisonCameraIntent.GalleryImageSelected -> if (acceptsInput) {
                // A recreated host can receive the picker result before the reference finishes loading.
                pendingGalleryUri = intent.uri
                composePendingSelection()
            }
            ComparisonCameraIntent.SwitchCamera -> if (acceptsInput && !state.isSwitchingCamera) {
                val facing = if (state.lensFacing == ComparisonLensFacing.BACK) {
                    ComparisonLensFacing.FRONT
                } else ComparisonLensFacing.BACK
                val frozen = if (state.previewReady) currentFrame() else null
                _uiState.update {
                    it.copy(
                        isSwitchingCamera = true, previewReady = false, switchFrame = frozen,
                        lensFacing = facing, captureState = CaptureState.Idle
                    )
                }
            }
        }
    }

    private fun loadReferenceImage(retry: Boolean) {
        _uiState.update { it.copy(referenceState = ReferenceImageState.Loading) }
        referenceJob = viewModelScope.launch {
            try {
                val bitmap = images.reference(referenceImageUrl, retry)
                _uiState.update { it.copy(referenceState = ReferenceImageState.Success(bitmap)) }
                composePendingSelection()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(referenceState = ReferenceImageState.Error(resources.getString(R.string.comparison_load_failed)))
                }
            }
        }
    }

    private fun composePendingSelection() {
        val uri = pendingGalleryUri ?: return
        val state = _uiState.value
        if (state.shouldClose || state.referenceState !is ReferenceImageState.Success) return
        pendingGalleryUri = null
        composePhoto(uri)
    }

    private fun currentFrame(): Bitmap? = try {
        previewView?.get()?.takeIf { it.previewStreamState.value == PreviewView.StreamState.STREAMING }?.bitmap
    } catch (e: RuntimeException) {
        Log.w(TAG, "Preview frame unavailable", e)
        null
    }

    /** Each lens gets a fresh PreviewView. A completed bind is not a frame-ready signal. */
    @MainThread
    internal fun bindCamera(owner: LifecycleOwner, view: PreviewView, lens: ComparisonLensFacing): () -> Unit {
        val active = WeakReference(view)
        previewView = active
        _uiState.update { it.copy(previewReady = false) }
        val app = view.context.applicationContext
        val future = ProcessCameraProvider.getInstance(app)
        var provider: ProcessCameraProvider? = null
        var preview: Preview? = null
        var cameraInfo: CameraInfo? = null
        fun isCurrent(): Boolean = previewView === active && owner.lifecycle.currentState != Lifecycle.State.DESTROYED &&
            _uiState.value.let { !it.shouldClose && it.lensFacing == lens && it.screenState is ComparisonScreenState.Camera }

        fun reportFailure(@StringRes error: Int) {
            if (!isCurrent()) return
            _uiState.update {
                it.copy(
                    previewReady = false, isSwitchingCamera = false, switchFrame = null,
                    errorMessage = resources.getString(error)
                )
            }
        }
        // Some unavailable devices stay pending without returning an error. Allow switching
        // back after a timeout, but never treat elapsed time as evidence of a valid frame.
        val timeout = Runnable {
            if (_uiState.value.isSwitchingCamera) reportFailure(R.string.camera_binding_failed)
        }
        if (_uiState.value.isSwitchingCamera) view.postDelayed(timeout, SWITCH_TIMEOUT_MS)
        val streamObserver = Observer<PreviewView.StreamState> { stream ->
            if (!isCurrent()) return@Observer
            if (stream == PreviewView.StreamState.STREAMING) {
                view.removeCallbacks(timeout)
                _uiState.update {
                    it.copy(previewReady = true, isSwitchingCamera = false, switchFrame = null, errorMessage = null)
                }
            } else {
                _uiState.update { it.copy(previewReady = false) }
            }
        }
        val cameraObserver = Observer<CameraState> { state ->
            if (state.error != null) reportFailure(R.string.camera_binding_failed)
        }
        future.addListener({
            if (!isCurrent()) return@addListener
            try {
                val cameras = future.get()
                provider = cameras
                val selector = if (lens == ComparisonLensFacing.FRONT) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else CameraSelector.DEFAULT_BACK_CAMERA
                val useCase = Preview.Builder().setTargetAspectRatio(AspectRatio.RATIO_16_9).build()
                useCase.surfaceProvider = view.surfaceProvider
                preview = useCase
                cameraInfo = cameras.bindToLifecycle(owner, selector, useCase).cameraInfo
                cameraInfo?.cameraState?.observe(owner, cameraObserver)
                view.previewStreamState.observe(owner, streamObserver)
            } catch (e: Exception) {
                Log.e(TAG, "Camera binding failed", e)
                reportFailure(if (provider == null) R.string.camera_initialization_failed else R.string.camera_binding_failed)
            }
        }, ContextCompat.getMainExecutor(app))
        return {
            if (previewView === active) {
                previewView = null
                _uiState.update { it.copy(previewReady = false) }
            }
            view.removeCallbacks(timeout)
            view.previewStreamState.removeObserver(streamObserver)
            cameraInfo?.cameraState?.removeObserver(cameraObserver)
            preview?.let { provider?.unbind(it) }
        }
    }

    private fun composePhoto(uri: Uri?) {
        val state = _uiState.value
        val reference = (state.referenceState as? ReferenceImageState.Success)?.bitmap ?: return
        val frame = if (uri == null) {
            _uiState.update { it.copy(captureState = CaptureState.Capturing) }
            val captured = currentFrame()
            if (captured == null) {
                fail(R.string.camera_capture_failed)
                return
            }
            captured
        } else null
        _uiState.update { it.copy(captureState = CaptureState.Composing(frame)) }
        composeJob = viewModelScope.launch {
            val original = try {
                when {
                    uri != null -> images.gallery(uri)
                    state.lensFacing == ComparisonLensFacing.FRONT -> withContext(Dispatchers.Default) {
                        BitmapComposer.mirrorBitmap(requireNotNull(frame))
                    }
                    else -> requireNotNull(frame)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(if (uri == null) R.string.camera_capture_failed else R.string.comparison_gallery_failed)
                return@launch
            }
            val cover = if (subjectCover.isBlank()) null else try {
                images.cover(subjectCover)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Optional artwork must not prevent the user from saving the comparison.
                null
            }
            try {
                val composed = withContext(Dispatchers.Default) {
                    ensureActive()
                    BitmapComposer.composePolaroidStyle(original, reference, cover, metadata)
                }
                _uiState.update {
                    it.copy(
                        captureState = CaptureState.Idle,
                        previewReady = false, isSwitchingCamera = false, switchFrame = null,
                        screenState = ComparisonScreenState.PhotoPreview(composed, original)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(R.string.comparison_compose_failed)
            }
        }
    }

    private fun confirmPhoto(preview: ComparisonScreenState.PhotoPreview) {
        // Claim the preview synchronously, before dispatching IO or waiting for a recomposition.
        _uiState.update { it.copy(captureState = CaptureState.Saving) }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    savePhotos(preview.composedBitmap, preview.originalBitmap)
                }
                _uiState.update {
                    it.copy(
                        // The completed route needs only the paths, not three retained bitmaps.
                        screenState = ComparisonScreenState.Camera,
                        referenceState = ReferenceImageState.Loading,
                        captureState = CaptureState.Saved(result.composedPhotoPath, result.originalPhotoPath),
                        shouldClose = true
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep the same preview so Retry needs neither the URI grant nor a second capture.
                fail(R.string.comparison_save_failed)
            }
        }
    }

    private fun retakePhoto() {
        _uiState.update { it.copy(screenState = ComparisonScreenState.Camera, captureState = CaptureState.Idle) }
    }

    private fun fail(@StringRes message: Int) {
        _uiState.update { it.copy(captureState = CaptureState.Error(resources.getString(message))) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    companion object {
        private const val TAG = "ComparisonCameraVM"
        private const val SWITCH_TIMEOUT_MS = 10000L
    }

    class Factory(
        private val context: Context,
        private val referenceImageUrl: String,
        private val pointName: String,
        private val subjectName: String,
        private val subjectCover: String,
        private val episode: String?,
        private val lat: Double,
        private val lng: Double
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ComparisonCameraViewModel::class.java)) {
                return ComparisonCameraViewModel(
                    context.applicationContext,
                    referenceImageUrl,
                    pointName,
                    subjectName,
                    subjectCover,
                    episode,
                    lat,
                    lng
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
