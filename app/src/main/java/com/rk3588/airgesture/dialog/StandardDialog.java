package com.rk3588.airgesture.dialog;

import android.app.Dialog;
import android.content.Context;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.rk3588.airgesture.R;
import com.rk3588.airgesture.config.DialogConfig;
import com.rk3588.airgesture.listener.DialogClickListener;
import com.rk3588.airgesture.view.AppFoucButton;


/***
 * 通用dialog,一句话，两个按钮
 */
public class StandardDialog implements IDialog {
    private final Context context;
    private final Dialog dialog;
    private DialogClickListener listener;
    public AppFoucButton btn_sure;
    private final AppFoucButton btn_no;
    public TextView dialog_title;
    public TextView view_text;


    public StandardDialog(Context context) {
        this(context, false);
    }

    public StandardDialog(Context context, boolean isSystemAlert) {
        this.context = context;
        dialog = new Dialog(context, R.style.MyDialog_Base);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View dialog_view = View.inflate(context, R.layout.dialog_standard, null);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(DialogConfig.getDialogWidth(), LinearLayout.LayoutParams.WRAP_CONTENT);
        dialog.setContentView(dialog_view, params);
        dialog.setCancelable(true);
        btn_sure = dialog_view.findViewById(R.id.btn_dialog_yes);
        btn_no = dialog_view.findViewById(R.id.btn_dialog_no);
        view_text = dialog_view.findViewById(R.id.view_text);
        dialog_title = dialog_view.findViewById(R.id.dialog_title);

        if (isSystemAlert) {
            Window window = dialog.getWindow();
            if (window != null) {
                window.setGravity(Gravity.CENTER);
                WindowManager.LayoutParams layoutParams = window.getAttributes();
                // 根据系统版本设置悬浮窗类型
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    layoutParams.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
                } else {
                    layoutParams.type = WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;
                }
                // 允许弹窗覆盖其他界面
                layoutParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
                window.setAttributes(layoutParams);
            }
        }

        initListener();
    }

    private void initListener() {
        btn_sure.setOnClickListener(v -> {
            if (listener != null) {
                listener.onClickSubmit();
            }
            dismiss();
        });

        btn_no.setOnClickListener(v -> {
            if (listener != null) {
                listener.onClickCancel();
            }
            dismiss();
        });
    }

    public void setCancelable(boolean canCancel) {
        dialog.setCancelable(canCancel);
    }

    public void show(String title, String content) {
        show(title, content, context.getString(com.mine.xpermission.R.string.submit_base), context.getString(com.mine.xpermission.R.string.cancel_base));
    }

    public void show(String title, String content, String btnSubmitTxt, String cancelTxt) {
        view_text.setText(content);
        dialog_title.setText(title);
        btn_sure.setText(btnSubmitTxt);
        btn_no.setText(cancelTxt);
        btn_sure.setVisibility(View.VISIBLE);
        btn_no.setVisibility(View.VISIBLE);
        showWithPosition();
    }


    public void hideCancelBtn() {
        if (btn_no != null) {
            btn_no.setVisibility(View.GONE);
        }
    }

    public void setSubmitBtnText(String text) {
        if (btn_sure != null) {
            btn_sure.setText(text);
        }
    }


    public boolean isShow() {
        if (dialog == null) {
            return false;
        }
        return dialog.isShowing();
    }


    public void dismiss() {
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
        }
    }

    public void setOnDialogClickListener(DialogClickListener listener) {
        this.listener = listener;
    }

    @Override
    public Dialog getDialog() {
        return dialog;
    }


}
