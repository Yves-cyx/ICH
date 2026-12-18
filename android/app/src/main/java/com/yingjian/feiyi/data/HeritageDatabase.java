package com.yingjian.feiyi.data;

import androidx.room.*;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.annotation.NonNull;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.yingjian.feiyi.data.Models.Heritage;
import com.yingjian.feiyi.data.Models.HeritageExperience;
import com.yingjian.feiyi.data.Models.HeritageSource;
import java.lang.reflect.Type;
import java.util.Collections;
import java.util.List;

@Database(entities = Heritage.class, version = 3, exportSchema = false)
@TypeConverters(HeritageDatabase.Converters.class)
public abstract class HeritageDatabase extends RoomDatabase {
    static final Migration ADD_COVER_URL = new Migration(1, 2) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE heritage ADD COLUMN coverUrl TEXT");
        }
    };

    static final Migration ADD_DETAIL_FIELDS = new Migration(2, 3) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE heritage ADD COLUMN features TEXT");
            db.execSQL("ALTER TABLE heritage ADD COLUMN background TEXT");
            db.execSQL("ALTER TABLE heritage ADD COLUMN sources TEXT");
            db.execSQL("ALTER TABLE heritage ADD COLUMN experiences TEXT");
        }
    };

    public static final class Converters {
        private static final Gson GSON = new Gson();
        private static final Type SOURCES = new TypeToken<List<HeritageSource>>() {}.getType();
        private static final Type EXPERIENCES = new TypeToken<List<HeritageExperience>>() {}.getType();

        @TypeConverter public static String fromSources(List<HeritageSource> list) {
            return list == null ? "[]" : GSON.toJson(list, SOURCES);
        }

        @TypeConverter public static List<HeritageSource> toSources(String raw) {
            if (raw == null || raw.isEmpty()) return Collections.emptyList();
            List<HeritageSource> parsed = GSON.fromJson(raw, SOURCES);
            return parsed == null ? Collections.emptyList() : parsed;
        }

        @TypeConverter public static String fromExperiences(List<HeritageExperience> list) {
            return list == null ? "[]" : GSON.toJson(list, EXPERIENCES);
        }

        @TypeConverter public static List<HeritageExperience> toExperiences(String raw) {
            if (raw == null || raw.isEmpty()) return Collections.emptyList();
            List<HeritageExperience> parsed = GSON.fromJson(raw, EXPERIENCES);
            return parsed == null ? Collections.emptyList() : parsed;
        }
    }

    public abstract Catalog catalog();

    @Dao
    public interface Catalog {
        @Query("SELECT * FROM heritage ORDER BY id")
        List<Heritage> read();

        @Query("SELECT * FROM heritage WHERE id = :id")
        Heritage detail(long id);

        @Query("DELETE FROM heritage")
        void clear();

        @Insert(onConflict = OnConflictStrategy.REPLACE)
        void write(List<Heritage> entries);

        @Insert(onConflict = OnConflictStrategy.REPLACE)
        void writeDetail(Heritage entry);
    }
}
