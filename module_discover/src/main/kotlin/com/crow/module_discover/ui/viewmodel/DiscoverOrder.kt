package com.crow.module_discover.ui.viewmodel

import com.crow.base.tools.paging.isOppositeOrderOf

internal fun DiscoverQuery.canReverseTo(requested: DiscoverQuery): Boolean =
    order.isOppositeOrderOf(requested.order) && copy(order = requested.order) == requested

internal fun CategoryFilter.canReverseTo(requested: CategoryFilter): Boolean =
    ordering.isOppositeOrderOf(requested.ordering) && copy(ordering = requested.ordering) == requested
