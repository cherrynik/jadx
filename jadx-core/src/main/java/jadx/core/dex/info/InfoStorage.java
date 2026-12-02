package jadx.core.dex.info;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import jadx.core.dex.instructions.args.ArgType;

public class InfoStorage {

	private final Map<ArgType, ClassInfo> classes = new ConcurrentHashMap<>();
	private final Map<FieldInfo, FieldInfo> fields = new ConcurrentHashMap<>();
	// use only one MethodInfo instance
	private final Map<MethodInfo, MethodInfo> uniqueMethods = new ConcurrentHashMap<>();
	// can contain same method with different ids (from different files)
	private final Map<Integer, MethodInfo> methods = new ConcurrentHashMap<>();

	private final Map<String, PackageInfo> packages = new ConcurrentHashMap<>();

	public ClassInfo getCls(ArgType type) {
		return classes.get(type);
	}

	public ClassInfo putCls(ClassInfo cls) {
		ClassInfo prev = classes.putIfAbsent(cls.getType(), cls);
		return prev == null ? cls : prev;
	}

	public MethodInfo getByUniqId(int id) {
		return methods.get(id);
	}

	public void putByUniqId(int id, MethodInfo mth) {
		methods.put(id, mth);
	}

	public MethodInfo putMethod(MethodInfo newMth) {
		MethodInfo prev = uniqueMethods.putIfAbsent(newMth, newMth);
		return prev == null ? newMth : prev;
	}

	public FieldInfo getField(FieldInfo field) {
		FieldInfo prev = fields.putIfAbsent(field, field);
		return prev == null ? field : prev;
	}

	public @Nullable PackageInfo getPkg(String fullName) {
		return packages.get(fullName);
	}

	public void putPkg(PackageInfo pkg) {
		packages.put(pkg.getFullName(), pkg);
	}
}
