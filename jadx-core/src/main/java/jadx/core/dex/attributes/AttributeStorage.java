package jadx.core.dex.attributes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLongFieldUpdater;
import java.util.function.Consumer;
import java.util.function.Supplier;

import jadx.api.plugins.input.data.annotations.IAnnotation;
import jadx.api.plugins.input.data.attributes.IJadxAttrType;
import jadx.api.plugins.input.data.attributes.IJadxAttribute;
import jadx.api.plugins.input.data.attributes.JadxAttrType;
import jadx.api.plugins.input.data.attributes.types.AnnotationsAttr;
import jadx.core.utils.Utils;
import jadx.core.utils.exceptions.JadxRuntimeException;

/**
 * Storage for different attribute types:<br>
 * 1. Flags - boolean attribute (set or not)<br>
 * 2. Attributes - class instance ({@link IJadxAttribute}) associated with an attribute type
 * ({@link IJadxAttrType})<br>
 */
public class AttributeStorage {

	public static AttributeStorage fromList(List<IJadxAttribute> list) {
		AttributeStorage storage = new AttributeStorage();
		storage.add(list);
		return storage;
	}

	static {
		int flagsCount = AFlag.values().length;
		if (flagsCount >= 64) {
			throw new JadxRuntimeException("Try to reduce flags count to 64 for use one long as bit mask, now " + flagsCount);
		}
	}

	private static final Map<IJadxAttrType<?>, IJadxAttribute> EMPTY_ATTRIBUTES = Collections.emptyMap();

	private static final AtomicLongFieldUpdater<AttributeStorage> FLAGS_UPDATER =
			AtomicLongFieldUpdater.newUpdater(AttributeStorage.class, "flags");
	private static final AtomicLongFieldUpdater<AttributeStorage> PINNED_FLAGS_UPDATER =
			AtomicLongFieldUpdater.newUpdater(AttributeStorage.class, "pinnedFlags");

	// bit per flag ordinal, flags can be set from other threads
	private volatile long flags;
	private volatile long pinnedFlags;
	// copy on write: readers access attributes without lock
	private volatile Map<IJadxAttrType<?>, IJadxAttribute> attributes;

	public AttributeStorage() {
		attributes = EMPTY_ATTRIBUTES;
	}

	public void add(AFlag flag) {
		FLAGS_UPDATER.accumulateAndGet(this, flagBit(flag), (bits, bit) -> bits | bit);
	}

	public void add(IJadxAttribute attr) {
		writeAttributes(map -> map.put(attr.getAttrType(), attr));
	}

	public void add(List<IJadxAttribute> list) {
		writeAttributes(map -> list.forEach(attr -> map.put(attr.getAttrType(), attr)));
	}

	public <T> void add(IJadxAttrType<AttrList<T>> type, T obj) {
		addAttrList(type, Collections.singletonList(obj));
	}

	public synchronized <T> void addAttrList(IJadxAttrType<AttrList<T>> type, List<T> attrList) {
		AttrList<T> list = get(type);
		List<T> newList = list != null ? new ArrayList<>(list.getList()) : new ArrayList<>(attrList.size());
		newList.addAll(attrList);
		add(new AttrList<>(type, newList));
	}

	public synchronized <T extends IJadxAttribute> T getOrAdd(IJadxAttrType<T> type, Supplier<T> attrFactory) {
		T attr = get(type);
		if (attr == null) {
			attr = attrFactory.get();
			add(attr);
		}
		return attr;
	}

	public void addAll(AttributeStorage otherList) {
		FLAGS_UPDATER.accumulateAndGet(this, otherList.flags, (bits, otherBits) -> bits | otherBits);
		if (!otherList.attributes.isEmpty()) {
			writeAttributes(m -> m.putAll(otherList.attributes));
		}
	}

	public boolean contains(AFlag flag) {
		return (flags & flagBit(flag)) != 0;
	}

	public <T extends IJadxAttribute> boolean contains(IJadxAttrType<T> type) {
		return attributes.containsKey(type);
	}

	@SuppressWarnings("unchecked")
	public <T extends IJadxAttribute> T get(IJadxAttrType<T> type) {
		return (T) attributes.get(type);
	}

	public IAnnotation getAnnotation(String cls) {
		AnnotationsAttr aList = get(JadxAttrType.ANNOTATION_LIST);
		return aList == null ? null : aList.get(cls);
	}

	public <T> List<T> getAll(IJadxAttrType<AttrList<T>> type) {
		AttrList<T> attrList = get(type);
		if (attrList == null) {
			return Collections.emptyList();
		}
		return Collections.unmodifiableList(attrList.getList());
	}

	public void remove(AFlag flag) {
		long flagBit = flagBit(flag);
		FLAGS_UPDATER.accumulateAndGet(this, ~flagBit, (bits, mask) -> bits & mask);
		if ((pinnedFlags & flagBit) != 0) {
			// removed flag should not be restored on unload
			PINNED_FLAGS_UPDATER.accumulateAndGet(this, ~flagBit, (bits, mask) -> bits & mask);
		}
	}

	public void pinCurrentFlags(Set<AFlag> excludedFlags) {
		long excludedBits = 0;
		for (AFlag flag : excludedFlags) {
			excludedBits |= flagBit(flag);
		}
		pinnedFlags = flags & ~excludedBits;
		// a remove(AFlag) between reading flags and writing pinnedFlags misses the pinned bit, drop it here
		PINNED_FLAGS_UPDATER.accumulateAndGet(this, flags, (pinned, current) -> pinned & current);
	}

	public void restorePinnedFlags() {
		flags = pinnedFlags;
	}

	public void clearFlags() {
		flags = 0;
		pinnedFlags = 0;
	}

	private static long flagBit(AFlag flag) {
		return 1L << flag.ordinal();
	}

	public <T extends IJadxAttribute> void remove(IJadxAttrType<T> type) {
		if (attributes.containsKey(type)) {
			writeAttributes(map -> map.remove(type));
		}
	}

	public void remove(IJadxAttribute attr) {
		if (attributes.get(attr.getAttrType()) == attr) {
			writeAttributes(map -> {
				IJadxAttrType<? extends IJadxAttribute> type = attr.getAttrType();
				IJadxAttribute a = map.get(type);
				if (a == attr) {
					map.remove(type);
				}
			});
		}
	}

	private void writeAttributes(Consumer<Map<IJadxAttrType<?>, IJadxAttribute>> mapConsumer) {
		synchronized (this) {
			Map<IJadxAttrType<?>, IJadxAttribute> newAttributes = new IdentityHashMap<>(attributes);
			mapConsumer.accept(newAttributes);
			attributes = newAttributes.isEmpty() ? EMPTY_ATTRIBUTES : newAttributes;
		}
	}

	public void unloadAttributes() {
		if (attributes.isEmpty()) {
			return;
		}
		writeAttributes(map -> map.entrySet().removeIf(entry -> !entry.getValue().keepLoaded()));
	}

	public List<String> getAttributeStrings() {
		long currentFlags = flags;
		int size = Long.bitCount(currentFlags) + attributes.size();
		if (size == 0) {
			return Collections.emptyList();
		}
		List<String> list = new ArrayList<>(size);
		for (AFlag a : AFlag.values()) {
			if ((currentFlags & flagBit(a)) != 0) {
				list.add(a.toString());
			}
		}
		for (IJadxAttribute a : attributes.values()) {
			list.add(a.toAttrString());
		}
		return list;
	}

	public boolean isEmpty() {
		return flags == 0 && attributes.isEmpty();
	}

	@Override
	public String toString() {
		List<String> list = getAttributeStrings();
		if (list.isEmpty()) {
			return "";
		}
		list.sort(String::compareTo);
		return "A[" + Utils.listToString(list) + ']';
	}
}
