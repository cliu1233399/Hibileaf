package io.github.cliu1233399.hibileaf

import java.io.*
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object Vault {
    private val header = "RIJI01".toByteArray()
    // Authenticate each chunk separately so large photo archives need bounded memory.
    private const val BLOCK = 256 * 1024
    fun write(file: File, stream: OutputStream, password: String) {
        stream.buffered().use { out ->
            if (password.isEmpty()) {
                file.inputStream().use { it.copyTo(out) }
                return
            }
            val random = SecureRandom()
            val salt = ByteArray(16).also(random::nextBytes)
            val prefix = ByteArray(8).also(random::nextBytes)
            out.write(header); out.write(salt); out.write(prefix)
            val crypt = blocks(password, salt, prefix, Cipher.ENCRYPT_MODE)
            file.inputStream().use { src ->
                val target = DataOutputStream(out)
                val buf = ByteArray(BLOCK)
                while (true) {
                    val count = src.read(buf).coerceAtLeast(0)
                    val bytes = crypt(buf,count)
                    target.writeInt(bytes.size)
                    target.write(bytes)
                    if (count == 0) break
                }
            }
        }
    }
    private fun blocks(password: String, salt: ByteArray, prefix: ByteArray, mode: Int): (ByteArray,Int)->ByteArray {
        val spec = PBEKeySpec(password.toCharArray(),salt,600000,256)
        val key = SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,"AES")
        spec.clearPassword()
        var sequence = 0
        return { buf, count ->
            val iv = java.nio.ByteBuffer.allocate(12).put(prefix).putInt(sequence++).array()
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(mode,key,GCMParameterSpec(128,iv))
            c.updateAAD(header)
            c.doFinal(buf,0,count)
        }
    }
    fun read(stream: InputStream, file: File, password: String) {
        DataInputStream(stream.buffered()).use { src ->
            val magic = ByteArray(header.size).also { src.readFully(it) }
            file.outputStream().buffered().use { out ->
                if (!magic.contentEquals(header)) {
                    require(magic[0] == 80.toByte() && magic[1] == 75.toByte())
                    out.write(magic); src.copyTo(out)
                    return
                }
                require(password.isNotEmpty())
                val salt = ByteArray(16).also { src.readFully(it) }
                val prefix = ByteArray(8).also { src.readFully(it) }
                val decrypt = blocks(password,salt,prefix,Cipher.DECRYPT_MODE)
                val buf = ByteArray(BLOCK + 16)
                while (true) {
                    val size = src.readInt()
                    require(size in 16..buf.size)
                    src.readFully(buf,0,size)
                    val plain = decrypt(buf,size)
                    if (plain.isEmpty()) { require(src.read() == -1); break }
                    out.write(plain)
                }
            }
        }
    }
}
