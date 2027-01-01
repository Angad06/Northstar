package com.eza.spicyex.xposed.platform;

import android.content.Context;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Reflection-based symbol resolver replacing DexKit inside Northstar's Morphe extension. */
public final class SpotifySymbolResolver implements AutoCloseable {
    private static final Set<String> AMBIGUITY_WARNINGS = ConcurrentHashMap.newKeySet();
    public final ResolvedSymbolCache cache;

    public SpotifySymbolResolver(Context context, ClassLoader loader, String moduleBuildId) {
        cache = new ResolvedSymbolCache(null, "morphe:" + (moduleBuildId == null ? "" : moduleBuildId), loader);
    }

    public Method trackMethod(Class<?> wrapper, Class<?> returnType) throws Exception {
        return trackMethod(cache, wrapper, returnType);
    }

    static Method trackMethod(ResolvedSymbolCache cache, Class<?> wrapper, Class<?> returnType)
            throws Exception {
        return cache.method("track." + wrapper.getName() + "." + returnType.getName(),
                method -> eligible(method, wrapper, returnType),
                () -> findTrackMethod(wrapper, returnType));
    }

    static Method findTrackMethod(Class<?> wrapper, Class<?> returnType) throws NoSuchMethodException {
        return selectTrackMethod(rankTrackCandidates(wrapper, returnType), wrapper, returnType);
    }

    static Ranked rankTrackCandidates(Class<?> wrapper, Class<?> returnType) {
        return rankTrackCandidates(wrapper, returnType, wrapper.getDeclaredMethods());
    }

    static Ranked rankTrackCandidates(Class<?> wrapper, Class<?> returnType, Method[] declared) {
        Map<String, Method> unique = new LinkedHashMap<>();
        for (Method method : declared) {
            if (eligible(method, wrapper, returnType)) {
                unique.putIfAbsent(ResolvedSymbolCache.signature(method), method);
            }
        }
        List<Method> ordered = new ArrayList<>(unique.values());
        ordered.sort((left, right) -> {
            int byScore = Integer.compare(candidateScore(right), candidateScore(left));
            if (byScore != 0) return byScore;
            return ResolvedSymbolCache.signature(left)
                    .compareTo(ResolvedSymbolCache.signature(right));
        });
        int topScore = ordered.isEmpty() ? -1 : candidateScore(ordered.get(0));
        boolean ambiguous = ordered.size() > 1 && candidateScore(ordered.get(1)) == topScore;
        return new Ranked(Collections.unmodifiableList(ordered), topScore, ambiguous);
    }

    static Method selectTrackMethod(Ranked ranked, Class<?> wrapper, Class<?> returnType)
            throws NoSuchMethodException {
        if (ranked.ordered.isEmpty()) {
            throw new NoSuchMethodException(wrapper.getName() + " track accessor " + returnType.getName());
        }
        Method winner = ranked.ordered.get(0);
        if (ranked.ambiguous) {
            String key = wrapper.getName() + '|' + returnType.getName();
            if (AMBIGUITY_WARNINGS.add(key)) {
                XpLog.log("[SpicyEX] Ambiguous track accessor on " + wrapper.getName());
            }
        }
        return winner;
    }

    private static boolean eligible(Method method, Class<?> wrapper, Class<?> returnType) {
        int modifiers = method.getModifiers();
        int required = Modifier.PUBLIC | Modifier.FINAL;
        return method.getDeclaringClass() == wrapper
                && method.getParameterCount() == 0
                && method.getReturnType() == returnType
                && (modifiers & required) == required
                && !Modifier.isStatic(modifiers)
                && !Modifier.isAbstract(modifiers);
    }

    private static int candidateScore(Method method) {
        int score = 0;
        if (!method.isSynthetic() && !method.isBridge()) score += 2;
        if (!Modifier.isNative(method.getModifiers())) score += 1;
        return score;
    }

    static final class Ranked {
        final List<Method> ordered;
        final int topScore;
        final boolean ambiguous;

        Ranked(List<Method> ordered, int topScore, boolean ambiguous) {
            this.ordered = ordered;
            this.topScore = topScore;
            this.ambiguous = ambiguous;
        }
    }

    @Override
    public void close() {
    }
}
