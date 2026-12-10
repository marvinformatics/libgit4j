package org.eclipse.jgit.lib;

import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

final class CaseFoldingSet extends AbstractSet<String> {

  private final Map<String, String> names;

  CaseFoldingSet(Map<String, String> namesByLowerCase) {
    names = namesByLowerCase;
  }

  @Override
  public boolean contains(Object needle) {
    return needle instanceof String s && names.containsKey(s.toLowerCase(Locale.ROOT));
  }

  @Override
  public Iterator<String> iterator() {
    Iterator<String> values = names.values().iterator();
    return new Iterator<>() {
      @Override
      public boolean hasNext() {
        return values.hasNext();
      }

      @Override
      public String next() {
        return values.next();
      }
    };
  }

  @Override
  public int size() {
    return names.size();
  }
}
