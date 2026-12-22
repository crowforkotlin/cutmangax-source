package com.crow.base.ui.dialog

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.fragment.app.DialogFragment
import androidx.viewbinding.ViewBinding
import com.crow.base.tools.extensions.error
import com.google.android.material.dialog.MaterialAlertDialogBuilder

abstract class BaseDialogFragment<out VB : ViewBinding> : AppCompatDialogFragment() {
    private var bindingRef: VB? = null
    protected val mBinding get() = bindingRef!!

    private var contextRef: Context? = null
    protected val mContext: Context get() = contextRef!!

    open fun isApplyDefaultStyle() = true

    abstract fun getViewBinding(layoutInflater: LayoutInflater): VB

    abstract fun MaterialAlertDialogBuilder.initDialog()

    override fun onCreate(savedInstanceState: Bundle?) {
        contextRef = requireContext()
        super.onCreate(savedInstanceState)
        if (isApplyDefaultStyle()) {
            setStyle(DialogFragment.STYLE_NORMAL, com.crow.base.R.style.BaseThemeDialogFragmentWithoutDim)
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): AlertDialog {
        bindingRef = getViewBinding(layoutInflater)
        val builder = MaterialAlertDialogBuilder(requireContext(), theme)
        builder.initDialog()
        builder.setView(mBinding.root)
        return builder.create()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        contextRef = null
        bindingRef = null
    }
}
