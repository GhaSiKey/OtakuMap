package com.gaoshiqi.otakumap

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.MutableLiveData
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gaoshiqi.image.loadSceneThumbnail
import com.gaoshiqi.otakumap.data.bean.TrendingSubjectItem
import com.gaoshiqi.otakumap.databinding.FragmentRankingBinding
import com.gaoshiqi.otakumap.trending.AnimeTrendingAdapter
import com.gaoshiqi.otakumap.utils.PageState
import com.gaoshiqi.otakumap.utils.RequestError
import com.gaoshiqi.otakumap.widget.LoadingStateView
import com.gaoshiqi.otakumap.widget.bindPagedList
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class RetryPresentationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = ContextThemeWrapper(instrumentation.targetContext, R.style.Theme_Bangumi)

    @Test
    fun firstPageAndAppendHaveDifferentRetryTargets() = instrumentation.runOnMainSync {
        val binding = FragmentRankingBinding.inflate(LayoutInflater.from(context))
        val list = binding.recyclerViewRanking
        list.layoutManager = LinearLayoutManager(context)
        val adapter = AnimeTrendingAdapter()
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        owner.lifecycle.currentState = Lifecycle.State.STARTED
        val state = MutableLiveData<PageState<TrendingSubjectItem>>()
        val item = Gson().fromJson("""{"subject":{"id":1,"name":"Title"}}""", TrendingSubjectItem::class.java)
        val error = RequestError(R.string.request_service_unavailable, 520)
        var refreshes = 0
        var appends = 0
        bindPagedList(owner, state, list, adapter, binding.swipeRefreshLayout, binding.loadingStateView,
            binding.retryBar, refresh = { refreshes++ }, loadMore = { appends++ })
        state.value = PageState(error = error)
        assertEquals(LoadingStateView.State.ERROR, binding.loadingStateView.getCurrentState())
        binding.loadingStateView.findViewById<View>(R.id.btn_action).performClick()
        assertEquals(1, refreshes)
        state.value = PageState(listOf(item), PageState.Operation.IDLE)
        assertEquals(LoadingStateView.State.HIDDEN, binding.loadingStateView.getCurrentState())
        state.value = PageState(listOf(item), PageState.Operation.APPEND, error)
        assertEquals(View.VISIBLE, binding.retryBar.root.visibility)
        assertEquals(View.VISIBLE, binding.swipeRefreshLayout.visibility)
        assertEquals(1, adapter.itemCount)
        assertTrue(binding.retryBar.retryMessage.text.contains("520"))
        binding.retryBar.retryButton.performClick()
        assertEquals(1, appends)
        assertEquals(View.GONE, binding.retryBar.root.visibility)
        state.value = PageState(listOf(item), PageState.Operation.REFRESH, error)
        binding.retryBar.retryButton.performClick()
        assertEquals(2, refreshes)
        owner.lifecycle.currentState = Lifecycle.State.DESTROYED
    }

    @Test
    fun thumbnailRetryCanRecoverAndCannotLeakIntoEmptyRow() {
        val failed = CountDownLatch(1)
        val recovered = CountDownLatch(1)
        val imageFile = File.createTempFile("scene", ".png", context.cacheDir)
        lateinit var image: AppCompatImageView
        lateinit var status: TextView
        try {
            instrumentation.runOnMainSync {
                status = TextView(context).apply {
                    doAfterTextChanged {
                        if (it.toString() == context.getString(com.gaoshiqi.image.R.string.scene_image_retry)) {
                            failed.countDown()
                        }
                    }
                }
                image = object : AppCompatImageView(context) {
                    override fun setImageDrawable(drawable: Drawable?) {
                        super.setImageDrawable(drawable)
                        if (drawable is BitmapDrawable && drawable.bitmap.getPixel(0, 0) == Color.GREEN) {
                            recovered.countDown()
                        }
                    }
                }
                image.layout(0, 0, 160, 90)
                image.loadSceneThumbnail(imageFile.absolutePath, R.drawable.placeholder_landscape, status)
            }
            assertTrue("Empty file should offer a retry", failed.await(5, TimeUnit.SECONDS))
            val bitmap = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.GREEN)
            imageFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            instrumentation.runOnMainSync {
                assertTrue(status.isClickable)
                assertEquals(View.VISIBLE, status.visibility)
                status.performClick()
            }
            assertTrue("Retry should bind the decoded image", recovered.await(5, TimeUnit.SECONDS))
            instrumentation.runOnMainSync {
                assertEquals(View.GONE, status.visibility)
                image.loadSceneThumbnail(null, R.drawable.placeholder_landscape, status)
                assertEquals(View.VISIBLE, status.visibility)
                assertEquals(context.getString(com.gaoshiqi.image.R.string.scene_image_missing), status.text.toString())
                assertFalse(status.hasOnClickListeners())
                assertFalse(status.isClickable)
            }
        } finally {
            imageFile.delete()
        }
    }
}
