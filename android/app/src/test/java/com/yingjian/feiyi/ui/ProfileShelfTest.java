package com.yingjian.feiyi.ui;

import com.yingjian.feiyi.data.Models.CraftWork;
import com.yingjian.feiyi.data.Models.Work;
import com.yingjian.feiyi.feature.craft.CraftWorks.SavedWork;
import java.io.File;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProfileShelfTest {
    @Test public void missingCloudDataShouldNotAppearAsARealEmptyCollection() {
        assertEquals("—", ProfileShelf.collectionCounter(0, true));
        assertEquals("00", ProfileShelf.collectionCounter(0, false));
        assertEquals("03", ProfileShelf.collectionCounter(3, true));
        assertEquals("12", ProfileShelf.collectionCounter(12, false));
    }

    @Test public void sameLocalAndCloudPieceIsCountedOnlyOnce() {
        CraftWork upload = new CraftWork();
        upload.clientId = "0270999b-8248-499b-875e-c0868bfce588";
        SavedWork local = new SavedWork(new File("tie_dye-" + upload.clientId + ".png"), "扎染", "");
        Work puppet = new Work();
        CraftWork extra = new CraftWork();
        extra.clientId = "d6c025de-40b8-48b4-a24c-3d8c096f2af7";
        assertEquals(List.of(local, extra, puppet),
                ProfileShelf.uniquePieces(List.of(local), List.of(upload, extra), List.of(puppet)));
    }
}
