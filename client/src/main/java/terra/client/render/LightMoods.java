package terra.client.render;

import java.io.Reader;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import terra.shared.data.DataException;

/** Lichtstimmungen aus assets/light/moods.json: ein Tagesverlauf und feste Stimmungen für Orte. */
public final class LightMoods {
    private static final double HOURS = 24;

    private record Moment(float hour, LightMood mood) {
    }

    private record Content(List<Moment> day, Map<String, LightMood> places) {
    }

    private final List<Moment> day;
    private final Map<String, LightMood> places;

    private LightMoods(Content content) {
        day = content.day;
        places = content.places;
    }

    public static LightMoods read(Reader reader) {
        Content content;
        try {
            content = new Gson().fromJson(reader, Content.class);
        } catch (JsonParseException e) {
            throw new DataException("moods.json ist kein gültiges JSON", e);
        }
        if (content == null || content.day == null || content.day.size() < 2 || content.places == null) {
            throw new DataException("moods.json ist unvollständig");
        }
        float last = -1;
        for (Moment moment : content.day) {
            if (moment == null || moment.mood == null || moment.hour <= last || moment.hour >= HOURS) {
                throw new DataException("moods.json: Uhrzeiten müssen aufsteigend zwischen 0 und 24 liegen");
            }
            moment.mood.validate(moment.hour + " Uhr");
            last = moment.hour;
        }
        content.places.forEach((name, mood) -> mood.validate(name));
        return new LightMoods(content);
    }

    /** Namen der Orte mit eigener Stimmung, in der Reihenfolge der Datei. */
    public List<String> placeNames() {
        return List.copyOf(places.keySet());
    }

    LightMood place(String name) {
        return places.get(name);
    }

    /** Mischt die beiden benachbarten Einträge, auch über Mitternacht hinweg. */
    LightMood at(double hour) {
        int next = 0;
        while (next < day.size() && day.get(next).hour <= hour) {
            next++;
        }
        Moment before = day.get(Math.floorMod(next - 1, day.size()));
        Moment after = day.get(next % day.size());
        double span = (after.hour - before.hour + HOURS) % HOURS;
        double passed = (hour - before.hour + HOURS) % HOURS;
        return LightMood.mix(before.mood, after.mood, (float) (passed / span));
    }
}
