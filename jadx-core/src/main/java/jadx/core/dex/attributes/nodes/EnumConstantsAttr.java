package jadx.core.dex.attributes.nodes;

import java.util.List;

import jadx.api.plugins.input.data.attributes.PinnedAttribute;
import jadx.core.dex.attributes.AType;
import jadx.core.dex.nodes.FieldNode;

// enum constants in ordinal order, kept after class unload for switches over enum in other classes
public class EnumConstantsAttr extends PinnedAttribute {

	private final List<FieldNode> fields;

	public EnumConstantsAttr(List<FieldNode> fields) {
		this.fields = fields;
	}

	public List<FieldNode> getFields() {
		return fields;
	}

	@Override
	public AType<EnumConstantsAttr> getAttrType() {
		return AType.ENUM_CONSTANTS;
	}

	@Override
	public String toString() {
		return "Enum constants: " + fields;
	}
}
