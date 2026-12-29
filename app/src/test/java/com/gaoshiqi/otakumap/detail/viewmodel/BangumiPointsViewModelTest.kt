package com.gaoshiqi.otakumap.detail.viewmodel

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.gaoshiqi.map.data.LitePoint
import com.gaoshiqi.otakumap.detail.adapter.PointListItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * 覆盖番剧详情与点位并行加载的两种到达顺序。
 * 修复前：点位先返回时 subjectName/subjectCover 为空，且之后不会回填。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BangumiPointsViewModelTest {

    @get:Rule
    val instantTaskRule = InstantTaskExecutorRule()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val points = listOf(
        LitePoint("a", null, "地点A", "https://img/a", "1", "30", listOf(35.0, 139.0)),
        LitePoint("b", null, "", "https://img/b", "2", null, listOf(35.1, 139.1)),
    )

    private fun BangumiPointsViewModel.publishedPoints(): List<LitePoint> {
        val state = state.value
        assertTrue("expected SUCCESS, got $state", state is BangumiPointsState.SUCCESS)
        return (state as BangumiPointsState.SUCCESS).data
            .filterIsInstance<PointListItem.Point>().map { it.litePoint }
    }

    @Test
    fun pointsArriveBeforeDetail_areRebindWithSubjectInfo() {
        val vm = BangumiPointsViewModel { points }

        vm.loadPoints(328609)
        assertTrue(vm.publishedPoints().all { it.subjectName.isEmpty() })

        vm.setSubjectInfo(328609, "孤独摇滚！", "https://cover")

        val bound = vm.publishedPoints()
        assertEquals(2, bound.size)
        assertTrue(bound.all { it.subjectId == 328609 })
        assertTrue(bound.all { it.subjectName == "孤独摇滚！" })
        assertTrue(bound.all { it.subjectCover == "https://cover" })
        assertEquals(bound, vm.getRawPoints())
    }

    @Test
    fun detailArrivesBeforePoints_pointsAreBound() {
        val vm = BangumiPointsViewModel { points }

        vm.setSubjectInfo(328609, "孤独摇滚！", "https://cover")
        vm.loadPoints(328609)

        assertTrue(vm.publishedPoints().all { it.subjectName == "孤独摇滚！" })
    }

    @Test
    fun loadPoints_isNotRepeatedForSameSubject() {
        var calls = 0
        val vm = BangumiPointsViewModel { calls++; points }

        vm.loadPoints(1)
        vm.loadPoints(1)

        assertEquals(1, calls)
    }

    @Test
    fun loadPoints_retriesAfterError() {
        var calls = 0
        val vm = BangumiPointsViewModel {
            calls++
            if (calls == 1) error("network") else points
        }

        vm.loadPoints(1)
        assertTrue(vm.state.value is BangumiPointsState.ERROR)

        vm.loadPoints(1)
        assertEquals(2, calls)
        assertEquals(2, vm.publishedPoints().size)
    }

    @Test
    fun missingPointFieldsAreNormalizedBeforeBindingAndParceling() {
        val raw = com.google.gson.Gson().fromJson(
            """[{"id":"a","name":null,"image":null},{"id":"b","ep":2,"geo":[35,139]},{}]""",
            Array<LitePoint>::class.java
        )
        val vm = BangumiPointsViewModel { raw.toList() }
        vm.setSubjectInfo(1, "Title", "")
        vm.loadPoints(1)

        val bound = vm.publishedPoints()
        assertEquals(listOf("b", "a"), bound.map { it.id })
        assertEquals(listOf("2", ""), vm.getEpisodeList())
        assertEquals("", bound.last().image)
        assertEquals("", bound.last().name)
        assertTrue(bound.last().geo.isEmpty())
    }

    @Test
    fun repairsMalformedSceneUrlBeforeBindingOrSaving() {
        val src = "https://image.anitabi.cn/points/554779/aeacb502_1798302372385.webp&plan=h160"
        val vm = BangumiPointsViewModel { listOf(points.first().copy(image = src)) }
        vm.loadPoints(554779)
        assertEquals(src.replace("&plan=", "?plan="), vm.getRawPoints().single().image)
    }

    @Test
    fun publishedPointsAreCopies_originalsUntouched() {
        val gate = CompletableDeferred<List<LitePoint>>()
        val vm = BangumiPointsViewModel { gate.await() }

        vm.loadPoints(1)
        gate.complete(points)
        vm.setSubjectInfo(1, "Name", "cover")

        assertTrue(points.all { it.subjectName.isEmpty() })
    }
}
