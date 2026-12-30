// Stops a client that blocks operating system input from also capturing the cursor.
//
// MouseHelper.grabMouse() and ungrabMouse() move and lock the real cursor through
// InputMappings.setCursorPosAndMode(long, int, double, double). Skipping only that
// method leaves the game's own "mouse grabbed" state, which harness input relies on,
// unchanged. The method is found by its signature because its name differs between
// development and reobfuscated games.
function initializeCoreMod() {
    var Opcodes = Java.type('org.objectweb.asm.Opcodes');
    var InsnList = Java.type('org.objectweb.asm.tree.InsnList');
    var InsnNode = Java.type('org.objectweb.asm.tree.InsnNode');
    var JumpInsnNode = Java.type('org.objectweb.asm.tree.JumpInsnNode');
    var LabelNode = Java.type('org.objectweb.asm.tree.LabelNode');
    var LdcInsnNode = Java.type('org.objectweb.asm.tree.LdcInsnNode');
    var MethodInsnNode = Java.type('org.objectweb.asm.tree.MethodInsnNode');

    return {
        'testkit_harness_cursor_capture': {
            'target': {
                'type': 'CLASS',
                'name': 'net.minecraft.client.util.InputMappings'
            },
            'transformer': function (classNode) {
                for (var i = 0; i < classNode.methods.size(); i++) {
                    var method = classNode.methods.get(i);
                    if (method.desc !== '(JIDD)V') {
                        continue;
                    }
                    var capture = new LabelNode();
                    var guard = new InsnList();
                    // Same property as ClientInputBlock.BLOCK_PROPERTY
                    guard.add(new LdcInsnNode('testkit.harness.block.os.input'));
                    guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC, 'java/lang/Boolean', 'getBoolean',
                        '(Ljava/lang/String;)Z', false));
                    guard.add(new JumpInsnNode(Opcodes.IFEQ, capture));
                    guard.add(new InsnNode(Opcodes.RETURN));
                    guard.add(capture);
                    method.instructions.insert(guard);
                }
                return classNode;
            }
        }
    };
}
