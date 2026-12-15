package com.faracreative.workvault.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey

/** Satu arsip: link atau file. Teks isi besar disimpan terpisah (ItemBody) agar daftar tetap ringan. */
@Entity(tableName = "item", indices = [Index("sha256"), Index("normUrl"), Index("folder"), Index("deletedAt")])
data class Item(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,                 // "link" | "file"
    val sub: String,                  // inaproc | maps | web | pdf | xlsx | doc | img | other
    val title: String,
    val url: String? = null,
    val normUrl: String? = null,
    val filePath: String? = null,     // relatif terhadap folder vault
    val mime: String? = null,
    val size: Long = 0,
    val sha256: String? = null,
    val folder: String,
    val status: String = "baru",      // baru | proses | selesai
    val remindAt: Long? = null,
    val pinned: Boolean = false,
    val clean: Boolean = false,       // arsip mandiri (tanpa jejak pengirim)
    val isNew: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val brand: String? = null,
    val tkdn: String? = null,
    val vendor: String? = null,
    val dpp: Long = 0,
    val rate: Double = 0.11,
    val priceSrc: String = "",        // "page" (dibaca) | "calc" (estimasi)
    val prevTotal: Long? = null,
    val priceChanged: Boolean = false,
    val lastChecked: Long = 0,
    val address: String? = null,
    val rating: String? = null,
    val hours: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val enriched: Boolean = false,
    val enrichTries: Int = 0,
    @ColumnInfo(defaultValue = "''") val tags: String = "",        // pisah koma
    val note: String? = null,
    @ColumnInfo(defaultValue = "0") val gross: Long = 0,                // harga di halaman INAPROC (sudah termasuk PPN), bila terbaca
    val thumb: String? = null,
    val origPath: String? = null,                                        // lokasi file asli (mis. folder WhatsApp). filePath = salinan WorkVault (null bila belum diamankan)                                           // gambar peta kecil (nama berkas di filesDir/thumbs)
    @ColumnInfo(defaultValue = "0") val priceTarget: Long = 0,        // beri tahu bila total <= nilai ini
) {
    val tagList: List<String> get() = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    val total: Long get() = dpp + Math.round(dpp * rate)
}

@Entity(tableName = "item_body")
data class ItemBody(@PrimaryKey val itemId: Long, val text: String)

@Entity(tableName = "sender", indices = [Index("itemId")])
data class Sender(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long,
    val name: String,
    val source: String,   // mis. "WhatsApp", "Outlook", "Folder", "PC"
    val chat: String,     // mis. "Grup Tim Alkes" / "Pribadi"
    val at: Long,
)

@Entity(tableName = "price_point", indices = [Index("itemId")])
data class PricePoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long,
    val at: Long,
    val total: Long,
)

@Entity(tableName = "folder")
data class Folder(@PrimaryKey val name: String, val colorIdx: Int, val sortOrder: Int)

/** Indeks pencarian penuh-teks (mandiri; rowid = Item.id). */
@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "item_fts")
data class ItemFts(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowId: Long,
    val title: String,
    val body: String,
    val meta: String,
)
