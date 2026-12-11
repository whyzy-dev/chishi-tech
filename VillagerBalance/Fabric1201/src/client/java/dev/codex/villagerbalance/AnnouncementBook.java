package dev.codex.villagerbalance;

import com.google.gson.JsonParser;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.screen.ingame.BookScreen;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

final class AnnouncementBook extends BookScreen {
    private static final String RESOURCE = "/assets/villager_balance/announcement.json";
    private static final StringVisitable NEW_LINE = StringVisitable.plain("\n");

    AnnouncementBook(TextRenderer renderer) {
        super(new Pages(paginate(renderer, readAnnouncement())));
    }

    private static Text readAnnouncement() {
        var stream = Objects.requireNonNull(AnnouncementBook.class.getResourceAsStream(RESOURCE), RESOURCE);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return Objects.requireNonNull(Text.Serializer.fromJson(JsonParser.parseReader(reader)), RESOURCE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<StringVisitable> paginate(TextRenderer renderer, Text notice) {
        List<StringVisitable> lines = renderer.getTextHandler().wrapLines(notice, MAX_TEXT_WIDTH, Style.EMPTY);
        List<StringVisitable> pages = new ArrayList<>();
        int linesPerPage = MAX_TEXT_HEIGHT / renderer.fontHeight;
        for (int start = 0; start < lines.size(); ) {
            if (lines.get(start).getString().isEmpty()) {
                start++;
                continue;
            }
            int end = Math.min(start + linesPerPage, lines.size());
            List<StringVisitable> page = new ArrayList<>();
            for (int i = start; i < end; i++) {
                if (i > start) {
                    page.add(NEW_LINE);
                }
                page.add(lines.get(i));
            }
            pages.add(StringVisitable.concat(page));
            start = end;
        }
        return pages;
    }

    private record Pages(List<StringVisitable> pages) implements Contents {
        @Override
        public int getPageCount() {
            return pages.size();
        }

        @Override
        public StringVisitable getPageUnchecked(int index) {
            return pages.get(index);
        }
    }
}
