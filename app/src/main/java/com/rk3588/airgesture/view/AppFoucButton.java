package com.rk3588.airgesture.view;

import android.content.Context;
import android.content.res.ColorStateList;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.MotionEvent;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

import com.rk3588.airgesture.R;


public class AppFoucButton extends AppCompatTextView {
    public AppFoucButton(Context context) {
        this(context, null);
    }

    public AppFoucButton(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    private static final ColorStateList COLOR_WHITE = ColorStateList.valueOf(0xffffffff);
    private static final ColorStateList COLOR_GREY = ColorStateList.valueOf(0xff373737);

    public AppFoucButton(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setSingleLine(true);  //确保单行显示
        setEllipsize(null);   // 不显示省略号
        setMinHeight((int) getResources().getDimension(R.dimen.dp_40));
        int hroPadding = (int) getResources().getDimension(R.dimen.dp_20);
        setPadding(hroPadding, 0, hroPadding, 0);
        setBackgroundResource(R.drawable.btn_fouces_white_line_blue_style);
        setGravity(Gravity.CENTER);

        // 检查 XML 中是否设置了 textSize
        if (!hasTextSizeInXml(attrs)) {
            // 只有在 XML 没有设置 textSize 时才使用默认值
            setTextSize(getResources().getDimension(R.dimen.sp_16));
        }

        setTextColor(COLOR_GREY);

        setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                setTextColor(COLOR_WHITE);
            } else {
                setTextColor(COLOR_GREY);
            }
        });

        setOnHoverListener((view, motionEvent) -> {
            int action = motionEvent.getAction();
            if (action == MotionEvent.ACTION_HOVER_ENTER) {
                setTextColor(COLOR_WHITE);
            } else if (action == MotionEvent.ACTION_HOVER_EXIT) {
                setTextColor(COLOR_GREY);
            }
            return false;
        });

        invalidate();
    }


    /**
     * 检查 AttributeSet 中是否包含 textSize 属性
     */
    private boolean hasTextSizeInXml(AttributeSet attrs) {
        if (attrs == null) {
            return false;
        }
        // 方法1：通过遍历属性查找
        for (int i = 0; i < attrs.getAttributeCount(); i++) {
            String attributeName = attrs.getAttributeName(i);
            if ("textSize".equals(attributeName)) {
                return true;
            }
        }
        return false;
    }

}
