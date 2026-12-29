package com.gaoshiqi.otakumap.data.bean

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BangumiModelTest {
    private val gson = Gson()

    @Test
    fun numericTypesWorkForAllCharactersAndActors() {
        for (character in CharacterType.entries) {
            for (actor in PersonType.entries) {
                val json = """{"id":1,"name":"A","type":${character.value},"relation":"主角",
                    "actors":[{"id":2,"name":"B","type":${actor.value},"career":["seiyu"]}]}"""
                val parsed = gson.fromJson(json, BangumiCharacter::class.java)
                assertEquals(character, parsed.type)
                assertEquals(actor, parsed.actors.orEmpty().single()?.type)
                assertEquals(PersonCareer.seiyu, parsed.actors.orEmpty().single()?.career?.single())
            }
        }
    }

    @Test
    fun missingActorsAndUnknownTypesAreSafe() {
        val parsed = gson.fromJson("""{"type":55}""", BangumiCharacter::class.java)
        assertNull(parsed.type)
        assertTrue(parsed.actors.isNullOrEmpty())
        assertNull(gson.fromJson("""{"type":99}""", Person::class.java).type)
        assertNull(CharacterType.fromValue(55))
        assertNull(PersonType.fromValue(99))
        assertEquals(CharacterType.CHARACTER, gson.fromJson("""{"type":"1"}""", BangumiCharacter::class.java).type)
    }

    @Test
    fun incompleteDetailStillProvidesSafeTitleAndCover() {
        for (json in listOf("""{"name":"Original"}""", """{"name":"Original","name_cn":null,"images":null}""")) {
            val detail = gson.fromJson(json, BangumiDetail::class.java)
            assertEquals("Original", detail.displayTitle())
            assertNull(detail.images?.coverUrl)
        }
        val detail = gson.fromJson(
            """{"name":"Original","name_cn":"中文","images":{"large":"  ","common":"cover.jpg"}}""",
            BangumiDetail::class.java
        )
        assertEquals("中文", detail.displayTitle())
        assertEquals("cover.jpg", detail.images?.coverUrl)
        assertEquals("", gson.fromJson("{}", BangumiDetail::class.java).displayTitle())
    }

    @Test
    fun trendingWithoutImagesOrRatingAndCommentsWithoutAvatarAreSafe() {
        val result = gson.fromJson(
            """{"data":[{"subject":{"id":123,"name":"Title"},"count":1}],"total":1}""",
            TrendingResponse::class.java
        )
        val subject = result.data.single().subject
        assertNull(subject.images?.coverUrl)
        assertNull(subject.rating?.score)
        val comment = gson.fromJson("""{"user":{"nickname":"A"}}""", CommentData::class.java)
        assertNull(comment.user?.avatar?.large)
    }

    @Test
    fun sharedCoverModelAcceptsPartialAndEmptyImages() {
        val json = """{"images":{"large":"","medium":"medium.jpg","small":"small.jpg"}}"""
        assertEquals("medium.jpg", gson.fromJson(json, SubjectSmall::class.java).images?.coverUrl)
        assertEquals("medium.jpg", gson.fromJson(json, SearchSubject::class.java).images?.coverUrl)
        assertNull(Images(large = " ").coverUrl)
    }
}
