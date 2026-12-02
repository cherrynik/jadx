package jadx.core.dex.attributes.nodes;

import java.util.HashSet;
import java.util.Set;

import jadx.api.plugins.input.data.attributes.PinnedAttribute;
import jadx.core.dex.attributes.AFlag;
import jadx.core.dex.attributes.AType;
import jadx.core.dex.info.AccessInfo;
import jadx.core.dex.info.FieldInfo;
import jadx.core.dex.nodes.ClassNode;
import jadx.core.dex.nodes.FieldNode;

// switch map fields hidden by switch users, pinned as users are not necessarily processed again
public class HiddenSwitchMapsAttr extends PinnedAttribute {

	public static void hideMapField(FieldNode mapField) {
		ClassNode mapCls = mapField.getParentClass();
		HiddenSwitchMapsAttr attr = getOrAdd(mapCls);
		synchronized (attr) {
			attr.hiddenFields.add(mapField.getFieldInfo());
			attr.apply(mapCls);
		}
	}

	public static void hideAgainAfterUnload(ClassNode cls) {
		HiddenSwitchMapsAttr attr = cls.get(AType.HIDDEN_SWITCH_MAPS);
		if (attr == null) {
			return;
		}
		synchronized (attr) {
			attr.apply(cls);
		}
	}

	private static HiddenSwitchMapsAttr getOrAdd(ClassNode mapCls) {
		HiddenSwitchMapsAttr attr = mapCls.get(AType.HIDDEN_SWITCH_MAPS);
		if (attr != null) {
			return attr;
		}
		synchronized (HiddenSwitchMapsAttr.class) {
			attr = mapCls.get(AType.HIDDEN_SWITCH_MAPS);
			if (attr == null) {
				attr = new HiddenSwitchMapsAttr();
				mapCls.addAttr(attr);
			}
			return attr;
		}
	}

	private final Set<FieldInfo> hiddenFields = new HashSet<>();

	/**
	 * If all static final synthetic fields have DONT_GENERATE => hide whole class
	 */
	private void apply(ClassNode mapCls) {
		boolean hideClass = true;
		for (FieldNode field : mapCls.getFields()) {
			if (hiddenFields.contains(field.getFieldInfo())) {
				field.add(AFlag.DONT_GENERATE);
			} else {
				AccessInfo af = field.getAccessFlags();
				if (af.isSynthetic() && af.isStatic() && af.isFinal()
						&& !field.contains(AFlag.DONT_GENERATE)) {
					hideClass = false;
				}
			}
		}
		if (hideClass) {
			mapCls.add(AFlag.DONT_GENERATE);
		}
	}

	@Override
	public AType<HiddenSwitchMapsAttr> getAttrType() {
		return AType.HIDDEN_SWITCH_MAPS;
	}

	@Override
	public synchronized String toString() {
		return "HIDDEN_SWITCH_MAPS: " + hiddenFields;
	}
}
