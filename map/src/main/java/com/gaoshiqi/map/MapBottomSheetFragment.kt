package com.gaoshiqi.map

import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.gaoshiqi.camera.ComparisonCameraModule
import com.gaoshiqi.camera.ComparisonPhotoData
import com.gaoshiqi.map.data.LitePoint
import com.gaoshiqi.map.databinding.FragmentMapBottomSheetBinding
import com.gaoshiqi.map.utils.GoogleMapUtils
import com.gaoshiqi.map.widget.bindBookmark
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.material.R
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch

/**
 * Created by gaoshiqi
 * on 2025/7/6 16:24
 * email: gaoshiqi@bilibili.com
 */
class MapBottomSheetFragment : BottomSheetDialogFragment(), OnMapReadyCallback {

    private var _binding: FragmentMapBottomSheetBinding? = null
    private val binding get() = _binding!!

    private var location: LatLng? = null
    private var name: String? = null

    // 完整的地点信息（用于收藏功能）
    private var litePoint: LitePoint? = null

    // MapView 是否已初始化
    private var isMapInitialized = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let { args ->
            location = LatLng(args.getDouble(ARG_LAT), args.getDouble(ARG_LNG))
            name = args.getString(ARG_NAME)
            litePoint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                args.getParcelable(ARG_POINT, LitePoint::class.java)
            } else {
                @Suppress("DEPRECATION")
                args.getParcelable(ARG_POINT)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMapBottomSheetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.tvTitle.text = name ?: getString(com.gaoshiqi.map.R.string.unnamed_point)

        setupOpenMapsButton()
        setupCameraButton()
        setupSaveButton()

        (dialog as? BottomSheetDialog)?.findViewById<View>(
            R.id.design_bottom_sheet
        )?.setBackgroundResource(android.R.color.transparent)

        // 延迟初始化地图，让弹窗先显示出来
        view.post { if (_binding?.root === view) initMapView() }
    }

    private fun initMapView() {
        binding.map.onCreate(null)
        binding.map.onResume()
        binding.map.getMapAsync(this)
        isMapInitialized = true
    }

    private fun setupOpenMapsButton() {
        binding.btnOpenMaps.setOnClickListener {
            val loc = location ?: return@setOnClickListener
            GoogleMapUtils.openInGoogleMaps(requireContext(), loc.latitude, loc.longitude, name)
        }
    }

    private fun setupCameraButton() {
        val point = litePoint
        if (point == null || point.image.isBlank()) {
            // 没有参考图，隐藏拍照按钮
            binding.btnCamera.visibility = View.GONE
            return
        }

        binding.btnCamera.setOnClickListener {
            // ComparisonPhotoData 要求名称非空；Anitabi 存在无名称点位，番剧名也可能尚未加载
            val data = ComparisonPhotoData(
                referenceImageUrl = point.image,
                pointName = point.displayName(getString(com.gaoshiqi.map.R.string.unnamed_point)),
                subjectName = point.subjectName.ifBlank {
                    getString(com.gaoshiqi.map.R.string.unknown_subject)
                },
                subjectCover = point.subjectCover,
                episode = point.ep,
                lat = point.lat(),
                lng = point.lng()
            )
            ComparisonCameraModule.startCamera(requireContext(), data)
            dismiss()
        }
    }

    private fun setupSaveButton() {
        val point = litePoint
        if (point == null || point.bookmarkId == null) {
            // 没有完整信息，隐藏收藏按钮
            binding.btnSave.visibility = View.GONE
            return
        }

        val model = PointBookmarkViewModel.from(requireActivity())
        val button = binding.btnSave
        button.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.observe(listOf(point.subjectId)).collect { state ->
                    button.bindBookmark(point, state, model::setSaved)
                }
            }
        }
    }

    override fun onMapReady(googleMap: GoogleMap) {
        // 地图回调可能晚于 onDestroyView 到达
        val b = _binding ?: return
        b.loadingContainer.visibility = View.GONE

        location?.let {
            googleMap.addMarker(
                MarkerOptions()
                    .position(it)
                    .title(name)
            )?.showInfoWindow()
            googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(it, 15f))
        }
    }

    override fun onResume() {
        super.onResume()
        // 仅在 MapView 初始化后才调用，避免 post 延迟导致的崩溃
        if (isMapInitialized) {
            _binding?.map?.onResume()
        }
    }

    override fun onPause() {
        super.onPause()
        if (isMapInitialized) _binding?.map?.onPause()
    }

    override fun onDestroyView() {
        if (isMapInitialized) _binding?.map?.onDestroy()
        isMapInitialized = false
        _binding = null
        super.onDestroyView()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        _binding?.map?.onLowMemory()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        _binding?.map?.onSaveInstanceState(outState)
    }

    companion object {
        private const val TAG = "MapBottomSheetFragment"
        private const val ARG_LAT = "latitude"
        private const val ARG_LNG = "longitude"
        private const val ARG_NAME = "name"
        private const val ARG_POINT = "point"

        /**
         * 显示地图弹窗（简单模式，无收藏功能）
         */
        fun show(fragmentManager: FragmentManager, lat: Double, lng: Double, name: String? = null) {
            if (fragmentManager.findFragmentByTag(TAG) != null) return

            val fragment = MapBottomSheetFragment().apply {
                arguments = Bundle().apply {
                    putDouble(ARG_LAT, lat)
                    putDouble(ARG_LNG, lng)
                    putString(ARG_NAME, name)
                }
            }
            fragment.show(fragmentManager, TAG)
        }

        /**
         * 显示地图弹窗（完整模式，支持收藏功能）。
         * 完整点位放在 arguments 中，弹窗重建（旋转、进程恢复）后仍可收藏和拍照。
         */
        fun show(fragmentManager: FragmentManager, point: LitePoint) {
            if (fragmentManager.findFragmentByTag(TAG) != null) return

            val fragment = MapBottomSheetFragment().apply {
                arguments = Bundle().apply {
                    putDouble(ARG_LAT, point.lat())
                    putDouble(ARG_LNG, point.lng())
                    putString(ARG_NAME, point.displayName().ifBlank { null })
                    putParcelable(ARG_POINT, point)
                }
            }
            fragment.show(fragmentManager, TAG)
        }
    }
}