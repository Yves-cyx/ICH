package com.yingjian.feiyi.data;

import com.yingjian.feiyi.data.Models.Heritage;
import com.yingjian.feiyi.data.Models.HeritagePage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** Select/publish on the UI thread. Page fetching runs on the catalog executor. */
public final class CatalogRequests {
    @FunctionalInterface public interface Fetch {
        HeritagePage get(String term, String category, Integer page, Integer size) throws IOException;
    }
    public record Query(String term, String category) {}

    private final int pageSize;
    private volatile Query current;
    private List<Heritage> results;

    public CatalogRequests(int pageSize) { this.pageSize = pageSize; }

    public Query select(String term, String category) {
        Query next = new Query(term, category);
        if (next.equals(current)) return null;
        results = null;
        current = term.isEmpty() && category.isEmpty() ? null : next;
        return current;
    }

    public List<Heritage> load(Query q, Fetch fetch) throws IOException {
        ArrayList<Heritage> items = new ArrayList<>();
        HashSet<Long> ids = new HashSet<>();
        Long total = null;
        for (int number = 1; q != null && q == current; number++) {
            HeritagePage page = fetch.get(q.term.isEmpty() ? null : q.term,
                    q.category.isEmpty() ? null : q.category, number, pageSize);
            if (number == 1) total = page.totalCount;
            if (!Objects.equals(total, page.totalCount) || page.items == null)
                throw new IOException("图鉴已更新，请重新检索");
            for (Heritage entry : page.items) {
                if (entry == null || !ids.add(entry.id)) throw new IOException("图鉴分页内容重复");
                items.add(entry);
            }
            if (total == null || items.size() == total) return items;
            if (total < items.size() || page.items.size() != pageSize)
                throw new IOException("图鉴分页不完整");
        }
        return null;
    }

    public boolean publish(Query q, List<Heritage> matches) {
        if (q == null || q != current || matches == null) return false;
        results = matches;
        return true;
    }

    public List<Heritage> itemsOr(List<Heritage> local) { return results == null ? local : results; }
}
