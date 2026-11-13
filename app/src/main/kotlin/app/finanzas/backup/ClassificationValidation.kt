package app.finanzas.backup

import app.finanzas.domain.CategoryStyle
import app.finanzas.domain.SplitPolicy
import app.finanzas.domain.TagPolicy
import app.finanzas.parser.MerchantName
import java.util.Locale

internal object ClassificationValidation {
    fun validate(s: BackupSnapshot): String? = tags(s) ?: categoriesAndMerchants(s) ?: splits(s)

    private fun tags(s: BackupSnapshot): String? {
        val tags = s.tags.associateBy { it.id }
        val txs = s.transactions.map { it.id }.toSet()
        return when {
            s.tags.size != tags.size -> "DUP_TAG"
            s.tags.map { it.name.lowercase(Locale.ROOT) }.distinct().size != s.tags.size -> "DUP_TAG_NAME"
            s.tags.any { !TagPolicy.validName(it.name) } -> "TAG_NAME"
            s.transactionTags.distinct().size != s.transactionTags.size -> "DUP_TAG_LINK"
            s.transactionTags.any { it.tagId !in tags || it.transactionId !in txs } -> "REF_TAG"
            else -> null
        }
    }

    private fun categoriesAndMerchants(s: BackupSnapshot): String? = when {
        s.categories.any { !CategoryStyle.valid(it, s.categories) } -> "CATEGORY_TREE"
        s.transactions.any { it.merchant != MerchantName.normalize(it.merchant) } -> "MERCHANT"
        s.overrides.any {
            it.field == "merchant" && it.value != MerchantName.normalize(it.value)
        } -> "MERCHANT_OVERRIDE"
        else -> null
    }

    private fun splits(s: BackupSnapshot): String? {
        val txs = s.transactions.associateBy { it.id }
        val categories = s.categories.map { it.id }.toSet()
        return when {
            s.splits.map { it.id }.distinct().size != s.splits.size -> "DUP_SPLIT"
            s.splits.any {
                it.transactionId !in txs || (it.categoryId != null && it.categoryId !in categories)
            } -> "REF_SPLIT"
            else -> s.splits.groupBy { it.transactionId }.firstNotNullOfOrNull { (id, lines) ->
                txs[id]?.let { SplitPolicy.validate(it, lines) }
            }
        }
    }
}
