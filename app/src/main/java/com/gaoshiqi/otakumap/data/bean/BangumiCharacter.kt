package com.gaoshiqi.otakumap.data.bean

import com.google.gson.annotations.SerializedName

/**
 * Created by gaoshiqi
 * on 2025/6/9 18:51
 * email: gaoshiqi@bilibili.com
 */
// 角色类型枚举
enum class CharacterType(val value: Int) {
    @SerializedName(value = "1", alternate = ["CHARACTER"]) CHARACTER(1),
    @SerializedName(value = "2", alternate = ["MECHANIC"]) MECHANIC(2),
    @SerializedName(value = "3", alternate = ["SHIP"]) SHIP(3),
    @SerializedName(value = "4", alternate = ["ORGANIZATION"]) ORGANIZATION(4);

    companion object {
        @JvmStatic
        fun fromValue(value: Int) = entries.firstOrNull { it.value == value }
    }
}

// 人物类型枚举
enum class PersonType(val value: Int) {
    @SerializedName(value = "1", alternate = ["INDIVIDUAL"]) INDIVIDUAL(1),
    @SerializedName(value = "2", alternate = ["CORPORATION"]) CORPORATION(2),
    @SerializedName(value = "3", alternate = ["ASSOCIATION"]) ASSOCIATION(3);

    companion object {
        @JvmStatic
        fun fromValue(value: Int) = entries.firstOrNull { it.value == value }
    }
}

// 职业枚举
enum class PersonCareer {
    producer, mangaka, artist, seiyu, writer, illustrator, actor
}

// 图片模型
data class PersonImages(
    val large: String?,
    val medium: String?,
    val small: String?,
    val grid: String?
)

// 人物模型
data class Person(
    val id: Int,
    val name: String,
    val type: PersonType?,
    val career: List<PersonCareer?>?,
    val images: PersonImages?,
    @SerializedName("short_summary") val shortSummary: String?,
    val locked: Boolean
)

// 关联角色模型
data class BangumiCharacter(
    val id: Int,
    val name: String,
    val type: CharacterType?,
    val images: PersonImages?,
    val relation: String,
    val actors: List<Person?>? = null
)
