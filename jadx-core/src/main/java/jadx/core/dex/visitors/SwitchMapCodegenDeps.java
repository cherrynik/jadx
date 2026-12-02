package jadx.core.dex.visitors;

import jadx.core.dex.info.AccessInfo;
import jadx.core.dex.instructions.args.ArgType;
import jadx.core.dex.nodes.ClassNode;
import jadx.core.dex.nodes.FieldNode;
import jadx.core.dex.nodes.MethodNode;
import jadx.core.dex.visitors.usage.UsageInfoVisitor;

// switch users hide map fields when processed, so they must run before the map class is generated
@JadxVisitor(
		name = "SwitchMapCodegenDeps",
		desc = "Process classes with switch over enum before switch map class code generation",
		runAfter = {
				UsageInfoVisitor.class
		}
)
public class SwitchMapCodegenDeps extends AbstractVisitor {

	private static final ArgType SWITCH_MAP_TYPE = ArgType.array(ArgType.INT);

	@Override
	public boolean visit(ClassNode cls) {
		ClassNode topCls = cls.getTopParentClass();
		for (FieldNode field : cls.getFields()) {
			if (isSwitchMapField(field)) {
				for (MethodNode useMth : field.getUseIn()) {
					ClassNode useTopCls = useMth.getTopParentClass();
					if (useTopCls != topCls) {
						topCls.addCodegenDep(useTopCls);
					}
				}
			}
		}
		return true;
	}

	private static boolean isSwitchMapField(FieldNode field) {
		AccessInfo accessFlags = field.getAccessFlags();
		return accessFlags.isStatic() && accessFlags.isSynthetic() && field.getType().equals(SWITCH_MAP_TYPE);
	}
}
