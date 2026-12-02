package jadx.core.dex.attributes;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReferenceFieldUpdater;
import java.util.function.Supplier;

import jadx.api.CommentsLevel;
import jadx.api.plugins.input.data.annotations.IAnnotation;
import jadx.api.plugins.input.data.attributes.IJadxAttrType;
import jadx.api.plugins.input.data.attributes.IJadxAttribute;
import jadx.core.Consts;
import jadx.core.dex.attributes.nodes.JadxCommentsAttr;
import jadx.core.utils.Utils;

public abstract class AttrNode implements IAttributeNode {

	private static final AttributeStorage EMPTY_ATTR_STORAGE = EmptyAttrStorage.INSTANCE;

	private static final AtomicReferenceFieldUpdater<AttrNode, AttributeStorage> STORAGE_UPDATER =
			AtomicReferenceFieldUpdater.newUpdater(AttrNode.class, AttributeStorage.class, "storage");

	// not reset to empty storage after removes: concurrent updates to the old storage would be lost
	private volatile AttributeStorage storage = EMPTY_ATTR_STORAGE;

	@Override
	public void add(AFlag flag) {
		initStorage().add(flag);
		if (Consts.DEBUG_ATTRIBUTES) {
			addDebugComment("Add flag " + flag + " at " + Utils.currentStackTrace(2));
		}
	}

	@Override
	public void addAttr(IJadxAttribute attr) {
		initStorage().add(attr);
		if (Consts.DEBUG_ATTRIBUTES) {
			addDebugComment("Add attribute " + attr.getClass().getSimpleName()
					+ ": " + attr + " at " + Utils.currentStackTrace(2));
		}
	}

	@Override
	public void addAttrs(List<IJadxAttribute> list) {
		if (list.isEmpty()) {
			return;
		}
		initStorage().add(list);
	}

	@Override
	public <T> void addAttr(IJadxAttrType<AttrList<T>> type, T obj) {
		initStorage().add(type, obj);
		if (Consts.DEBUG_ATTRIBUTES) {
			addDebugComment("Add attribute " + obj + " at " + Utils.currentStackTrace(2));
		}
	}

	public <T> void addAttr(IJadxAttrType<AttrList<T>> type, List<T> list) {
		initStorage().addAttrList(type, list);
	}

	public <T extends IJadxAttribute> T getOrAddAttr(IJadxAttrType<T> type, Supplier<T> attrFactory) {
		T attr = get(type);
		if (attr != null) {
			return attr;
		}
		return initStorage().getOrAdd(type, attrFactory);
	}

	@Override
	public void copyAttributesFrom(AttrNode attrNode) {
		AttributeStorage copyFrom = attrNode.storage;
		if (!copyFrom.isEmpty()) {
			initStorage().addAll(copyFrom);
		}
	}

	@Override
	public <T extends IJadxAttribute> void copyAttributeFrom(AttrNode attrNode, AType<T> attrType) {
		IJadxAttribute attr = attrNode.get(attrType);
		if (attr != null) {
			this.addAttr(attr);
		}
	}

	/**
	 * Remove attribute in this node, add copy from other if exists
	 */
	@Override
	public <T extends IJadxAttribute> void rewriteAttributeFrom(AttrNode attrNode, AType<T> attrType) {
		remove(attrType);
		copyAttributeFrom(attrNode, attrType);
	}

	private AttributeStorage initStorage() {
		AttributeStorage store = storage;
		// clearAttributes can reset the storage to empty after the CAS, retry
		while (store == EMPTY_ATTR_STORAGE) {
			STORAGE_UPDATER.compareAndSet(this, EMPTY_ATTR_STORAGE, new AttributeStorage());
			store = storage;
		}
		return store;
	}

	@Override
	public boolean contains(AFlag flag) {
		return storage.contains(flag);
	}

	@Override
	public <T extends IJadxAttribute> boolean contains(IJadxAttrType<T> type) {
		return storage.contains(type);
	}

	@Override
	public <T extends IJadxAttribute> T get(IJadxAttrType<T> type) {
		return storage.get(type);
	}

	@Override
	public IAnnotation getAnnotation(String cls) {
		return storage.getAnnotation(cls);
	}

	@Override
	public <T> List<T> getAll(IJadxAttrType<AttrList<T>> type) {
		return storage.getAll(type);
	}

	@Override
	public void remove(AFlag flag) {
		storage.remove(flag);
	}

	@Override
	public <T extends IJadxAttribute> void remove(IJadxAttrType<T> type) {
		storage.remove(type);
	}

	@Override
	public void removeAttr(IJadxAttribute attr) {
		storage.remove(attr);
	}

	@Override
	public void clearAttributes() {
		storage = EMPTY_ATTR_STORAGE;
	}

	public void unloadAttributes() {
		if (storage == EMPTY_ATTR_STORAGE) {
			return;
		}
		storage.unloadAttributes();
		storage.restorePinnedFlags();
	}

	public void pinCurrentFlags(Set<AFlag> excludedFlags) {
		AttributeStorage store = storage;
		if (store != EMPTY_ATTR_STORAGE) {
			store.pinCurrentFlags(excludedFlags);
		}
	}

	public void clearFlags() {
		AttributeStorage store = storage;
		if (store != EMPTY_ATTR_STORAGE) {
			store.clearFlags();
		}
	}

	@Override
	public List<String> getAttributesStringsList() {
		return storage.getAttributeStrings();
	}

	@Override
	public String getAttributesString() {
		return storage.toString();
	}

	@Override
	public boolean isAttrStorageEmpty() {
		return storage.isEmpty();
	}

	private void addDebugComment(String msg) {
		getOrAddAttr(AType.JADX_COMMENTS, JadxCommentsAttr::new).add(CommentsLevel.DEBUG, msg);
	}
}
