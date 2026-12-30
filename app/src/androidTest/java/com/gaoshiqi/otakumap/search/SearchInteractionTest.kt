package com.gaoshiqi.otakumap.search

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.children
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.GeneralLocation
import androidx.test.espresso.action.GeneralSwipeAction
import androidx.test.espresso.action.Press
import androidx.test.espresso.action.Swipe
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.data.bean.SearchRequest
import com.gaoshiqi.otakumap.data.bean.SearchSubject
import com.gaoshiqi.otakumap.data.bean.SearchSubjectsResponse
import com.gaoshiqi.otakumap.databinding.ActivitySearchBinding
import com.gaoshiqi.otakumap.databinding.FragmentSearchFilterBinding
import com.gaoshiqi.otakumap.search.adapter.SearchResultAdapter
import com.gaoshiqi.otakumap.search.filter.NsfwOption
import com.gaoshiqi.otakumap.search.filter.SearchFilterBottomSheet
import com.gaoshiqi.otakumap.search.filter.SearchFilterState
import com.gaoshiqi.otakumap.search.filter.SortOption
import com.gaoshiqi.otakumap.search.filter.SubjectType
import com.gaoshiqi.otakumap.widget.LoadingStateView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class SearchInteractionTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as Application
    private val SearchActivity.ui get() = ActivitySearchBinding.bind(findViewById(R.id.main))
    private val SearchActivity.model get() = ViewModelProvider(this)[SearchViewModel::class.java]
    private val SearchActivity.sheet get() =
        supportFragmentManager.findFragmentByTag(SearchFilterBottomSheet.TAG) as SearchFilterBottomSheet
    private val SearchActivity.form get() = FragmentSearchFilterBinding.bind(sheet.requireView())

    private fun SearchActivity.showFilters(): FragmentSearchFilterBinding {
        ui.ivFilter.performClick()
        supportFragmentManager.executePendingTransactions()
        return form
    }

    private fun ChipGroup.option(key: Any) = children.filterIsInstance<Chip>().single { it.tag == key }

    @Test
    fun draftSurvivesRecreationAndInvalidBoundsNeverChangeAppliedFilters() {
        // Use the production SavedStateViewModelFactory here. No valid request is submitted.
        ActivityScenario.launch(SearchActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val orientation = activity.resources.configuration.orientation
                InstrumentationRegistry.getArguments().getString("expectedOrientation")?.let {
                    assertEquals(it, if (orientation == Configuration.ORIENTATION_LANDSCAPE) "landscape" else "portrait")
                }
                activity.showFilters().apply {
                    activity.ui.ivFilter.performClick()
                    assertEquals(1, activity.supportFragmentManager.fragments.filterIsInstance<SearchFilterBottomSheet>().size)
                    chipGroupSort.option(SortOption.SCORE).performClick()
                    chipGroupType.option(SubjectType.ANIME).performClick()
                    assertEquals(View.VISIBLE, tvAllTypes.visibility)
                    chipGroupNsfw.option(NsfwOption.EXCLUDE).performClick()
                    etTag.setText("Sci-Fi")
                    btnAddTag.performClick()
                    etTag.setText("draft")
                    etDateStart.setText("2024-03-01")
                    etDateEnd.setText("2024-02-29")
                    rangeRating.etMin.setText("9.1")
                    rangeRating.etMax.setText("7.2")
                    rangeRatingCount.etMin.setText("-5")
                    rangeRatingCount.etMax.setText("1000")
                    rangeRank.etMin.setText("1")
                    rangeRank.etMax.setText("0")
                }
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                activity.form.apply {
                    assertTrue(chipGroupSort.option(SortOption.SCORE).isChecked)
                    assertTrue(chipGroupType.checkedChipIds.isEmpty())
                    assertEquals(View.VISIBLE, tvAllTypes.visibility)
                    assertTrue(chipGroupNsfw.option(NsfwOption.EXCLUDE).isChecked)
                    assertEquals("Sci-Fi", (chipGroupTags.getChildAt(0) as Chip).text.toString())
                    assertEquals("draft", etTag.text.toString())
                    assertEquals("2024-03-01", etDateStart.text.toString())
                    assertEquals("2024-02-29", etDateEnd.text.toString())
                    assertEquals("9.1", rangeRating.etMin.text.toString())
                    assertEquals("7.2", rangeRating.etMax.text.toString())
                    assertEquals("-5", rangeRatingCount.etMin.text.toString())
                    assertEquals("1000", rangeRatingCount.etMax.text.toString())
                    assertEquals("1", rangeRank.etMin.text.toString())
                    assertEquals("0", rangeRank.etMax.text.toString())
                    btnApply.performClick()
                    assertFalse(tilDateEnd.error.isNullOrBlank())
                    assertFalse(rangeRating.tilMax.error.isNullOrBlank())
                    assertFalse(rangeRatingCount.tilMin.error.isNullOrBlank())
                    assertFalse(rangeRank.tilMax.error.isNullOrBlank())
                    assertTrue(activity.sheet.requireDialog().isShowing)
                    assertEquals(SearchFilterState.DEFAULT, activity.model.filterState.value)
                    btnReset.performClick()
                    assertNull(tilDateEnd.error)
                    assertNull(rangeRank.tilMax.error)
                    assertEquals(0, chipGroupTags.childCount)
                    assertTrue(etTag.text.isNullOrEmpty())
                    assertTrue(chipGroupType.option(SubjectType.ANIME).isChecked)
                    btnApply.performClick()
                    assertSame(SearchState.Idle, activity.model.state.value)
                }
            }
        }
    }

    @Test
    fun draggingTheHandleDismissesWithoutSubmittingTheDraft() {
        ActivityScenario.launch(SearchActivity::class.java).use { scenario ->
            val dismissed = CountDownLatch(1)
            scenario.onActivity { activity ->
                activity.showFilters().apply {
                    chipGroupSort.option(SortOption.HEAT).performClick()
                    root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                        override fun onViewAttachedToWindow(v: View) = Unit
                        override fun onViewDetachedFromWindow(v: View) = dismissed.countDown()
                    })
                }
            }
            onView(withId(R.id.drag_handle_area)).inRoot(isDialog()).perform(
                GeneralSwipeAction(Swipe.FAST, GeneralLocation.CENTER, { handle ->
                    val point = GeneralLocation.CENTER.calculateCoordinates(handle)
                    point[1] += (handle.parent as View).height * 0.75f
                    point
                }, Press.FINGER)
            )
            assertTrue("Drag did not dismiss the filter sheet", dismissed.await(5, TimeUnit.SECONDS))
            scenario.onActivity {
                assertEquals(SearchFilterState.DEFAULT, it.model.filterState.value)
                assertSame(SearchState.Idle, it.model.state.value)
            }
        }
    }

    @Test
    fun restoredDatePickerWritesOnlyItsOriginalEndpoint() {
        ActivityScenario.launch(SearchActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showFilters().apply {
                    etDateStart.setText("2024-01-01")
                    etDateEnd.setText("2024-02-29")
                    assertTrue(etDateStart.isFocusable && etDateEnd.isFocusable)
                    assertFalse(etDateEnd.showSoftInputOnFocus)
                    assertNull(etDateEnd.keyListener)
                    etDateEnd.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
                    etDateEnd.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
                    etDateEnd.text?.clear()
                }
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                val picker = activity.sheet.childFragmentManager.fragments.filterIsInstance<MaterialDatePicker<*>>().single()
                assertTrue(activity.form.etDateEnd.text.isNullOrEmpty())
                picker.requireDialog().findViewById<View>(com.google.android.material.R.id.confirm_button).performClick()
                assertEquals("2024-02-29", activity.form.etDateEnd.text.toString())
                assertEquals("2024-01-01", activity.form.etDateStart.text.toString())
            }
        }
    }

    @Test
    fun applyAndRemoveUseCurrentInputButRetryKeepsTheOriginalRequest() {
        val calls = mutableListOf<SearchRequest>()
        val fetch: SearchPageFetcher = { _, _, request ->
            calls += request
            throw UnknownHostException()
        }
        withSearch(fetch) { scenario ->
            scenario.onActivity { activity ->
                val ui = activity.ui
                ui.searchBar.setText("A")
                ui.tvSearch.performClick()
                assertEquals(LoadingStateView.State.ERROR, ui.loadingStateView.getCurrentState())
                ui.searchBar.setText(" B ")
                ui.loadingStateView.findViewById<View>(R.id.btn_action).performClick()
                assertEquals(listOf("A", "A"), calls.map { it.keyword })
                activity.showFilters().apply {
                    etTag.setText(" Drama ") // Apply directly instead of pressing the add button.
                    chipGroupSort.option(SortOption.HEAT).performClick()
                    btnApply.performClick()
                }
                assertEquals("B", calls.last().keyword)
                assertEquals("heat", calls.last().sort)
                assertEquals(listOf("Drama"), calls.last().filter?.tag)
                assertNull(calls.last().filter?.metaTags)
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                assertEquals(3, calls.size)
                val ui = activity.ui
                ui.searchBar.setText("C")
                val tag = ui.chipGroupActiveFilters.children.filterIsInstance<Chip>().single { it.text.toString() == "Drama" }
                tag.performCloseIconClick()
                assertEquals("C", calls.last().keyword)
                assertNull(calls.last().filter?.tag)
                assertEquals("heat", calls.last().sort)
                ui.searchBar.text.clear()
                assertEquals("", calls.last().keyword)
                assertEquals("heat", calls.last().sort)
                assertEquals(5, calls.size)
            }
            scenario.onActivity { activity ->
                (activity.ui.chipGroupActiveFilters.getChildAt(0) as Chip).performCloseIconClick()
                assertSame(SearchState.Idle, activity.model.state.value)
                assertEquals(5, calls.size)
                assertEquals(View.VISIBLE, activity.ui.idleContentContainer.visibility)
            }
        }
    }

    @Test
    fun detailPublicTagAndAppendRetrySurviveRecreationAndEditedInput() {
        val calls = mutableListOf<Pair<Int, SearchRequest>>()
        val fetch: SearchPageFetcher = { _, offset, request ->
            calls += offset to request
            when (calls.size) {
                1 -> SearchSubjectsResponse(List(10) { SearchSubject(id = it + 1, name = "row $it") }, 11, 10, 0)
                2 -> throw UnknownHostException()
                else -> SearchSubjectsResponse(listOf(SearchSubject(id = 11)), 11, 10, 10)
            }
        }
        withSearch(fetch, SearchActivity.metaTagIntent(app, " 科幻 ")) { scenario ->
            scenario.onActivity { activity ->
                assertEquals(listOf("科幻"), calls.first().second.filter?.metaTags)
                assertNull(calls.first().second.filter?.tag)
                assertEquals("", calls.first().second.keyword)
                val label = activity.getString(R.string.filter_value_format, activity.getString(R.string.filter_meta_tag), "科幻")
                assertEquals(label, (activity.ui.chipGroupActiveFilters.getChildAt(0) as Chip).text.toString())
                activity.ui.searchBar.setText("not submitted")
                activity.model.handleIntent(SearchIntent.LoadMore)
                assertEquals(View.VISIBLE, activity.ui.retryBar.root.visibility)
                assertEquals(10, activity.ui.rvSearchResult.adapter?.itemCount)
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                assertEquals("not submitted", activity.ui.searchBar.text.toString())
                assertEquals(10, activity.ui.rvSearchResult.adapter?.itemCount)
                assertEquals(2, calls.size)
                activity.ui.retryBar.retryButton.performClick()
                assertEquals(listOf(0, 10, 10), calls.map { it.first })
                assertTrue(calls.all { it.second == calls.first().second })
                assertEquals(11, activity.ui.rvSearchResult.adapter?.itemCount)
                assertEquals(View.GONE, activity.ui.retryBar.root.visibility)
                assertFalse((activity.model.state.value as SearchState.Success).hasMore)
            }
        }
    }

    @Test
    fun scrollListenerAppendsOnlyNewRowsAndStopsOnRepeatedPage() {
        val offsets = mutableListOf<Int>()
        val appended = CountDownLatch(1)
        val repeated = CountDownLatch(1)
        val fetch: SearchPageFetcher = { _, offset, _ ->
            offsets += offset
            val ids = when (offset) {
                0 -> 1..10
                10 -> (10..19).also { appended.countDown() }
                20 -> (10..19).also { repeated.countDown() }
                else -> error("Unexpected offset $offset")
            }
            SearchSubjectsResponse(ids.map { SearchSubject(id = it) }, 100, 10, offset)
        }
        withSearch(fetch, SearchActivity.metaTagIntent(app, "TV")) { scenario ->
            scenario.onActivity { it.ui.rvSearchResult.scrollToPosition(9) }
            assertTrue("First scroll did not append", appended.await(8, TimeUnit.SECONDS))
            scenario.onActivity {
                assertEquals(19, it.ui.rvSearchResult.adapter?.itemCount)
                it.ui.rvSearchResult.scrollToPosition(18)
            }
            assertTrue("Second scroll did not append", repeated.await(8, TimeUnit.SECONDS))
            scenario.onActivity {
                val state = it.model.state.value as SearchState.Success
                assertEquals((1..19).toList(), state.data.map { row -> row.id })
                assertFalse(state.hasMore)
                assertEquals(listOf(0, 10, 20), offsets)
            }
        }
    }

    @Test
    fun allTypesAndBothTagSourcesRoundTripAndNullTagEntriesAreIgnored() {
        val requests = mutableListOf<SearchRequest>()
        val row = Gson().fromJson(
            """{"id":1,"tags":[null,{"name":" "},{"name":"known","count":2}]}""", SearchSubject::class.java
        )
        val fetch: SearchPageFetcher = { _, _, request ->
            requests += request
            SearchSubjectsResponse(listOf(row), 1)
        }
        withSearch(fetch, SearchActivity.metaTagIntent(app, "TV")) { scenario ->
            scenario.onActivity { activity ->
                val list = activity.ui.rvSearchResult
                val holder = SearchResultAdapter().onCreateViewHolder(list, 0)
                holder.setView(row)
                val tags = holder.itemView.findViewById<LinearLayout>(R.id.tag_container)
                assertEquals("known", (tags.children.single() as TextView).text.toString())
                holder.setView(SearchSubject(id = 2))
                assertEquals(View.GONE, tags.visibility)
                assertEquals(0, tags.childCount)
                activity.showFilters().apply {
                    chipGroupType.option(SubjectType.ANIME).performClick()
                    etTag.setText(" Film ")
                    btnApply.performClick()
                }
                assertEquals(listOf("Film"), requests.last().filter?.tag)
                assertEquals(listOf("TV"), requests.last().filter?.metaTags)
                assertNull(requests.last().filter?.type)
            }
            scenario.onActivity { activity ->
                val chips = activity.ui.chipGroupActiveFilters.children.filterIsInstance<Chip>().toList()
                assertEquals(3, chips.size)
                assertEquals(activity.getString(R.string.filter_all_types), chips[0].text.toString())
                chips[1].performCloseIconClick()
                assertNull(requests.last().filter?.metaTags)
                assertEquals(listOf("Film"), requests.last().filter?.tag)
                assertEquals(3, requests.size)
            }
        }
    }

    /** Fill the Activity's store before it resolves by viewModels(). No test hooks in the app or live network. */
    private fun withSearch(
        fetch: SearchPageFetcher,
        intent: Intent = Intent(app, SearchActivity::class.java),
        test: (ActivityScenario<SearchActivity>) -> Unit
    ) {
        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, state: Bundle?) {
                if (activity !is SearchActivity) return
                ViewModelProvider(activity, object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        modelClass.cast(SearchViewModel(app, SavedStateHandle(), fetch))!!
                })[SearchViewModel::class.java]
            }
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        }
        app.registerActivityLifecycleCallbacks(callbacks)
        try {
            ActivityScenario.launch<SearchActivity>(intent).use(test)
        } finally {
            app.unregisterActivityLifecycleCallbacks(callbacks)
        }
    }
}
