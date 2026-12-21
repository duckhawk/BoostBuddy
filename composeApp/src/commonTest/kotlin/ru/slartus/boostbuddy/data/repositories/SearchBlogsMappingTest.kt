package ru.slartus.boostbuddy.data.repositories

import kotlinx.serialization.json.Json
import ru.slartus.boostbuddy.data.api.model.RemoteSearchBlogsResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchBlogsMappingTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun mapsFoundBlogs() {
        val response = json.decodeFromString<RemoteSearchBlogsResponse>(
            """
            {
                "data": {
                    "searchBlogs": [
                        {
                            "rank": 1,
                            "blog": {
                                "blogUrl": "author",
                                "title": "Блог автора",
                                "owner": {"name": "Автор", "avatarUrl": "https://images.boosty.to/a.png"},
                                "count": {"subscribers": 10}
                            }
                        },
                        {"rank": 2, "blog": {"blogUrl": "no-title", "owner": {"name": "Без заголовка"}}}
                    ]
                },
                "extra": {"offset": "2", "isLast": false}
            }
            """.trimIndent()
        )

        assertEquals(
            listOf(
                Blog(
                    title = "Блог автора",
                    blogUrl = "author",
                    owner = Owner(name = "Автор", avatarUrl = "https://images.boosty.to/a.png"),
                ),
                Blog(
                    title = "",
                    blogUrl = "no-title",
                    owner = Owner(name = "Без заголовка", avatarUrl = null),
                ),
            ),
            response.toBlogs()
        )
    }

    @Test
    fun dropsResultsThatCannotBeOpened() {
        val response = json.decodeFromString<RemoteSearchBlogsResponse>(
            """
            {
                "data": {
                    "searchBlogs": [
                        {"rank": 1},
                        {"rank": 2, "blog": {"title": "Без адреса", "owner": {"name": "Автор"}}},
                        {"rank": 3, "blog": {"blogUrl": "no-owner", "title": "Без владельца"}},
                        {"rank": 4, "blog": {"blogUrl": "blank-owner", "owner": {"name": " "}}}
                    ]
                }
            }
            """.trimIndent()
        )

        assertTrue(response.toBlogs().isEmpty())
    }

    @Test
    fun emptyResponseGivesNoBlogs() {
        assertTrue(json.decodeFromString<RemoteSearchBlogsResponse>("{}").toBlogs().isEmpty())
    }
}
