package com.voiceconnect.app.ui

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.voiceconnect.app.data.AppException
import com.voiceconnect.core.model.Page
import kotlinx.coroutines.flow.Flow

private class CursorPagingSource<T : Any>(
    private val load: suspend (key: String?, size: Int) -> Page<T>,
) : PagingSource<String, T>() {
    override fun getRefreshKey(state: PagingState<String, T>): String? = null

    override suspend fun load(params: LoadParams<String>): LoadResult<String, T> = try {
        val page = load(params.key, params.loadSize)
        LoadResult.Page(page.items, prevKey = null, nextKey = page.nextKey)
    } catch (e: AppException) {
        LoadResult.Error(e)
    }
}

/** 20 items per page, the next page requested 5 items before the end. No placeholders. */
fun <T : Any> cursorPager(pageSize: Int = 20, load: suspend (key: String?, size: Int) -> Page<T>): Flow<PagingData<T>> =
    Pager(PagingConfig(pageSize = pageSize, initialLoadSize = pageSize, prefetchDistance = 5, enablePlaceholders = false)) {
        CursorPagingSource(load)
    }.flow
