package com.yingjian.feiyi.ui.stage;

import android.os.Bundle;
import android.widget.Button;

import androidx.appcompat.app.AppCompatActivity;

import com.yingjian.feiyi.R;

public final class TheatreActivity extends AppCompatActivity {
    private TheatreView board;
    private Button lamp;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_theatre);
        board = findViewById(R.id.board);
        lamp = findViewById(R.id.lamp);
        if (state != null) {
            board.restore(state.getFloat("x", TheatreView.HOME_X), state.getFloat("y", TheatreView.HOME_Y),
                    state.getBoolean("reversed"), state.getBoolean("lit", true));
        }
        labelLamp();
        lamp.setOnClickListener(view -> {
            board.toggleLight();
            labelLamp();
        });
        findViewById(R.id.leave).setOnClickListener(view -> finish());
        findViewById(R.id.flip).setOnClickListener(view -> board.flip());
        findViewById(R.id.pose).setOnClickListener(view -> board.performPose());
        findViewById(R.id.reset).setOnClickListener(view -> board.resetPosition());
    }

    private void labelLamp() {
        lamp.setText(board.isLit() ? R.string.theatre_lights_off : R.string.theatre_lights_on);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putFloat("x", board.positionX());
        state.putFloat("y", board.positionY());
        state.putBoolean("reversed", board.isReversed());
        state.putBoolean("lit", board.isLit());
    }
}
