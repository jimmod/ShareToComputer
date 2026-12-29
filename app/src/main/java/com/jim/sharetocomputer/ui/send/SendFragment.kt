/*
 *     This file is part of Share To Computer  Copyright (C) 2019  Jimmy <https://github.com/jimmod/ShareToComputer>.
 *
 *     Share To Computer is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     Share To Computer is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with Share To Computer.  If not, see <https://www.gnu.org/licenses/>.
 *
 */
package com.jim.sharetocomputer.ui.send

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.jim.sharetocomputer.R
import com.jim.sharetocomputer.ShareRequest
import com.jim.sharetocomputer.databinding.FragmentSendBinding
import com.jim.sharetocomputer.logging.MyLog
import org.koin.androidx.viewmodel.ext.android.viewModel


class SendFragment : Fragment() {

    private val sendViewModel: SendViewModel by viewModel()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        MyLog.i("onCreate")
        sendViewModel.activity = requireActivity()
        val binding = FragmentSendBinding.inflate(inflater, container, false)
        binding.lifecycleOwner = this
        binding.viewModel = sendViewModel
        binding.shareText.setOnClickListener {
            showShareTextDialog()
        }
        return binding.root
    }

    private fun showShareTextDialog() {
        val input = EditText(requireContext()).apply {
            hint = getString(R.string.share_text_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
        }
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.share_text)
            .setView(input)
            .setPositiveButton(R.string.share) { _, _ ->
                sendViewModel.shareText(input.text.toString())
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        MyLog.i("onDestroy")
        super.onDestroyView()
    }

    companion object {
        private const val ARGS_REQUEST = "request"

        fun createBundle(request: ShareRequest): Bundle {
            return Bundle().apply {
                putParcelable(ARGS_REQUEST, request)
            }
        }

        fun newInstance() = SendFragment()
    }

}
