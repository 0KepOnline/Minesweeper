package net.scenariopla.minesweeper.agent;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableSet;
import net.minecraft.server.v1_5_R3.*;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.IllegalClassFormatException;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.*;
import java.util.zip.GZIPInputStream;

public final class MinesweeperDetours {

    private static final class Transformer implements ClassFileTransformer {
        private final Set<String> changedClassNames = Collections.synchronizedSet(new HashSet<>());
        private volatile Throwable failure;



        @Override
        public byte[] transform(ClassLoader classLoader,
                                String className,
                                Class<?> classBeingRedefined,
                                ProtectionDomain protectionDomain,
                                byte[] classfileBuffer) throws IllegalClassFormatException {
            if (className == null || !TARGET_CLASSES.contains(className)) {
                return null;
            }
            try {
                ClassReader classReader = new ClassReader(classfileBuffer);
                ClassNode classNode = new ClassNode(Opcodes.ASM5);
                classReader.accept(classNode, 0);

                if (className.equals(COMPRESSED_STREAM_TOOLS)) {
                    patchCompressed(findMethod(classNode,
                                               "a",
                                               "([B)L" + COMPOUND + ";"));
                } else if (className.equals(NETWORK_MANAGER)) {
                    patchNetworkManager(classNode);
                } else {
                    MethodNode loadMethodNode = findMethod(classNode,
                                                          "load",
                                                          "(Ljava/io/DataInput;)V");
                    if (className.equals(LIST)) {
                        wrapInGuard(loadMethodNode,
                                    "enterNested",
                                    "exitNested",
                                    Opcodes.RETURN,
                                    className + ".load");
                        patchFirstReadInt(loadMethodNode, "checkListLength");
                    } else if (className.equals(COMPOUND)) {
                        wrapInGuard(loadMethodNode,
                                    "enterNested",
                                    "exitNested",
                                    Opcodes.RETURN,
                                    className + ".load");
                    } else {
                        // NBTTagByteArray and NBTTagIntArray
                        patchFirstReadInt(loadMethodNode, "checkByteArrayLength");
                    }
                }

                ClassWriter classWriter = new ClassWriter(classReader, ClassWriter.COMPUTE_MAXS);
                classNode.accept(classWriter);
                changedClassNames.add(className);
                return classWriter.toByteArray();
            } catch (Throwable exception) {
                failure = exception;
                IllegalClassFormatException illegalClassFormatException =
                        new IllegalClassFormatException("Unable to transform " + className);
                illegalClassFormatException.initCause(exception);
                throw illegalClassFormatException;
            }
        }
    }


    private static final String LIST = Type.getInternalName(NBTTagList.class);
    private static final String INT_ARRAY = Type.getInternalName(NBTTagIntArray.class);
    private static final String BYTE_ARRAY = Type.getInternalName(NBTTagByteArray.class);
    private static final String COMPOUND = Type.getInternalName(NBTTagCompound.class);
    private static final String COMPRESSED_STREAM_TOOLS = Type.getInternalName(NBTCompressedStreamTools.class);
    private static final String NETWORK_MANAGER = Type.getInternalName(NetworkManager.class);
    private static final Set<String> TARGET_CLASSES = ImmutableSet.of(
            LIST,
            COMPOUND,
            BYTE_ARRAY,
            INT_ARRAY,
            COMPRESSED_STREAM_TOOLS,
            NETWORK_MANAGER
    );

    private static final String GZIP = Type.getInternalName(GZIPInputStream.class);
    private static final String GUARD_GZIP = Type.getInternalName(GuardGZIPInputStream.class);
    private static final String GUARD_STATE = Type.getInternalName(GuardState.class);


    private static volatile boolean isInstalled;


    private MinesweeperDetours() { }



    private static MethodNode findMethod(ClassNode classNode, String methodName, String methodDescriptor) {
        // raw list is a bug in asm 5.2
        for (Object methodObject : classNode.methods) {
            MethodNode methodNode = (MethodNode) methodObject;
            if (methodNode.name.equals(methodName) && methodNode.desc.equals(methodDescriptor)) {
                return methodNode;
            }
        }
        throw new IllegalStateException("Can't find a method " + classNode.name + "." + methodName + methodDescriptor);
    }

    private static MethodInsnNode guardCall(String methodName, String methodDescriptor) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, GUARD_STATE, methodName, methodDescriptor, false);
    }

    @SuppressWarnings("unchecked")
    private static void wrapInGuard(MethodNode methodNode,
                                    String enterMethodName,
                                    String exitMethodName,
                                    int returnOpcode,
                                    String methodDescription) {
        InsnList enterInstructionList = new InsnList();
        enterInstructionList.add(guardCall(enterMethodName, "()V"));
        LabelNode startLabelNode = new LabelNode();
        enterInstructionList.add(startLabelNode);
        methodNode.instructions.insert(enterInstructionList);

        int returnCount = 0;
        for (AbstractInsnNode abstractInstructionNode : methodNode.instructions.toArray()) {
            if (abstractInstructionNode.getOpcode() == returnOpcode) {
                methodNode.instructions.insertBefore(abstractInstructionNode,
                                                     guardCall(exitMethodName, "()V"));
                returnCount++;
            }
        }
        Preconditions.checkState(returnCount == 1,
                                 "Unexpected %s structure", methodDescription);

        LabelNode endLabelNode = new LabelNode();
        LabelNode handlerLabelNode = new LabelNode();
        methodNode.instructions.add(endLabelNode);
        methodNode.instructions.add(handlerLabelNode);

        int exceptionLocalIndex = methodNode.maxLocals++;
        methodNode.instructions.add(new VarInsnNode(Opcodes.ASTORE, exceptionLocalIndex));
        methodNode.instructions.add(guardCall(exitMethodName, "()V"));
        methodNode.instructions.add(new VarInsnNode(Opcodes.ALOAD, exceptionLocalIndex));
        methodNode.instructions.add(new InsnNode(Opcodes.ATHROW));

        methodNode.tryCatchBlocks.add(new TryCatchBlockNode(startLabelNode, endLabelNode, handlerLabelNode, null));
    }

    private static AbstractInsnNode findNextAstore(AbstractInsnNode startAbstractInstructionNode) {
        AbstractInsnNode abstractInstructionNode = startAbstractInstructionNode.getNext();
        while (abstractInstructionNode != null
                && !(abstractInstructionNode instanceof VarInsnNode
                && abstractInstructionNode.getOpcode() == Opcodes.ASTORE)) {
            abstractInstructionNode = abstractInstructionNode.getNext();
        }
        if (abstractInstructionNode == null) {
            throw new IllegalStateException("NBT root store not found");
        }
        return abstractInstructionNode;
    }


    private static void patchFirstReadInt(MethodNode methodNode, String guardMethodName) {
        for (AbstractInsnNode abstractInstructionNode : methodNode.instructions.toArray()) {
            if (abstractInstructionNode instanceof MethodInsnNode) {
                MethodInsnNode methodInstructionNode = (MethodInsnNode) abstractInstructionNode;
                if (methodInstructionNode.owner.equals("java/io/DataInput")
                        && methodInstructionNode.name.equals("readInt")
                        && methodInstructionNode.desc.equals("()I")) {
                    methodNode.instructions.insert(methodInstructionNode,
                                                   guardCall(guardMethodName, "(I)I"));
                    return;
                }
            }
        }
        throw new IllegalStateException("DataInput.readInt not found in " + methodNode.name);
    }

    private static void patchCompressed(MethodNode methodNode) {
        boolean replacedNew = false;
        boolean replacedConstructor = false;
        boolean insertedDrain = false;

        for (AbstractInsnNode abstractInstructionNode : methodNode.instructions.toArray()) {
            if (abstractInstructionNode instanceof TypeInsnNode) {
                TypeInsnNode typeInstructionNode = (TypeInsnNode) abstractInstructionNode;
                if (typeInstructionNode.getOpcode() == Opcodes.NEW && typeInstructionNode.desc.equals(GZIP)) {
                    typeInstructionNode.desc = GUARD_GZIP;
                    replacedNew = true;
                }
            }
            if (abstractInstructionNode instanceof MethodInsnNode) {
                MethodInsnNode methodInstructionNode = (MethodInsnNode) abstractInstructionNode;
                if (methodInstructionNode.getOpcode() == Opcodes.INVOKESPECIAL
                        && methodInstructionNode.owner.equals(GZIP)
                        && methodInstructionNode.name.equals("<init>")
                        && methodInstructionNode.desc.equals("(Ljava/io/InputStream;)V")) {
                    methodInstructionNode.owner = GUARD_GZIP;
                    replacedConstructor = true;
                }
                if (methodInstructionNode.getOpcode() == Opcodes.INVOKESTATIC
                        && methodInstructionNode.owner.equals(COMPRESSED_STREAM_TOOLS)
                        && methodInstructionNode.name.equals("a")
                        && methodInstructionNode.desc.equals("(Ljava/io/DataInput;)L" + COMPOUND + ";")) {
                    // rest of the stream has to be drained to count the inflated size
                    AbstractInsnNode nextAbstractInstructionNode = findNextAstore(methodInstructionNode);
                    InsnList drainInstructionList = new InsnList();
                    drainInstructionList.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    drainInstructionList.add(guardCall("drain",
                                                       "(Ljava/io/InputStream;)V"));
                    methodNode.instructions.insert(nextAbstractInstructionNode, drainInstructionList);
                    insertedDrain = true;
                }
            }
        }
        Preconditions.checkState(replacedNew && replacedConstructor && insertedDrain,
                                 "Unexpected %s.a structure", COMPRESSED_STREAM_TOOLS);

        wrapInGuard(methodNode,
                    "beginPacket",
                    "endPacket",
                    Opcodes.ARETURN,
                    COMPRESSED_STREAM_TOOLS + ".a");
    }

    private static void patchNetworkManager(ClassNode classNode) {
        // a(Exception): if (GuardState.onReadFailure(this.connection, exception)) return;
        LabelNode closeLabelNode = new LabelNode();
        InsnList failureInstructionList = new InsnList();
        failureInstructionList.add(new VarInsnNode(Opcodes.ALOAD, 0));
        failureInstructionList.add(new FieldInsnNode(Opcodes.GETFIELD, NETWORK_MANAGER, "connection",
                                   Type.getDescriptor(Connection.class)));
        failureInstructionList.add(new VarInsnNode(Opcodes.ALOAD, 1));
        failureInstructionList.add(guardCall("onReadFailure",
                                             "(Ljava/lang/Object;Ljava/lang/Exception;)Z"));
        failureInstructionList.add(new JumpInsnNode(Opcodes.IFEQ, closeLabelNode));
        failureInstructionList.add(new InsnNode(Opcodes.RETURN));
        failureInstructionList.add(closeLabelNode);
        failureInstructionList.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        findMethod(classNode,
                   "a",
                   "(Ljava/lang/Exception;)V").instructions.insert(failureInstructionList);

        // i(): if (GuardState.isReadingStopped()) return false;
        LabelNode readLabelNode = new LabelNode();
        InsnList readInstructionList = new InsnList();
        readInstructionList.add(guardCall("isReadingStopped", "()Z"));
        readInstructionList.add(new JumpInsnNode(Opcodes.IFEQ, readLabelNode));
        readInstructionList.add(new InsnNode(Opcodes.ICONST_0));
        readInstructionList.add(new InsnNode(Opcodes.IRETURN));
        readInstructionList.add(readLabelNode);
        readInstructionList.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        findMethod(classNode,
                   "i",
                   "()Z").instructions.insert(readInstructionList);
    }


    public static synchronized void install(Instrumentation instrumentation) throws Exception {
        if (isInstalled) {
            return;
        }
        if (!instrumentation.isRetransformClassesSupported()) {
            throw new IllegalStateException("Retransformation unavailable");
        }
        List<Class<?>> loadedTargetClasses = new ArrayList<>();
        for (Class<?> loadedClass : instrumentation.getAllLoadedClasses()) {
            String className = loadedClass.getName().replace('.', '/');
            if (TARGET_CLASSES.contains(className)) {
                if (!instrumentation.isModifiableClass(loadedClass)) {
                    throw new IllegalStateException("Class " + className + " is unmodifiable");
                }
                loadedTargetClasses.add(loadedClass);
            }
        }

        Transformer transformer = new Transformer();
        instrumentation.addTransformer(transformer, true);
        boolean installationSucceeded = false;
        try {
            if (!loadedTargetClasses.isEmpty()) {
                instrumentation.retransformClasses(loadedTargetClasses.toArray(new Class<?>[0]));
            }
            if (transformer.failure != null) {
                throw new IllegalStateException("NBT transformation failed", transformer.failure);
            }
            for (Class<?> loadedClass : loadedTargetClasses) {
                String className = loadedClass.getName().replace('.', '/');
                if (!transformer.changedClassNames.contains(className)) {
                    throw new IllegalStateException(className + " is not transformed");
                }
            }
            isInstalled = true;
            installationSucceeded = true;
        } finally {
            if (!installationSucceeded) {
                instrumentation.removeTransformer(transformer);
            }
        }
    }


    @SuppressWarnings("unused")
    public static boolean isInstalled() {
        return isInstalled;
    }
}
