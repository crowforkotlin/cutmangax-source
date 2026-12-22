package com.crow.base.model.bean

import androidx.appcompat.app.AlertDialog
import androidx.viewbinding.ViewBinding

/**
 * ● BaseMdDialogBean
 *
 * ● 2025/6/2 14:52
 * @author crowforkotlin
 * @formatter:on
 */
class BaseMdDialogBean<VB : ViewBinding>(
    val mBinding: VB,
    val mAlertDialog: AlertDialog,
)
