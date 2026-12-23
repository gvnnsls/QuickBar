package dev.quickbar.search

import java.text.Normalizer

internal class Catalog {
    data class Item(val id:String, val label:String, val key:String, val alias:String, val rank:Int, val tags:Set<String>)
    private var items = emptyList<Item>()
    private val marks=Regex("\\p{M}+")
    private fun fold(s:String)=Normalizer.normalize(s.trim().lowercase(),Normalizer.Form.NFD).replace(marks,"")

    fun replace(labels:Map<String,String>, alias:(String)->String, rank:(String)->Int, tags:(String)->String={""}) {
        items=labels.map { (id,name)->Item(id,name,fold(name),fold(alias(id)),rank(id.substringBefore('/')),
            tags(id).split(',').map(::fold).filter(String::isNotEmpty).toSet()) }
            .sortedWith(compareByDescending<Item>{it.rank}.thenBy{it.key}.thenBy{it.id})
    }
    fun find(text:String, favorite:((String)->Boolean)?=null):List<Item> {
        val key=fold(text)
        if(favorite!=null) return items.asSequence().filter{favorite(it.id)}.take(5).toList()
        if(key.isEmpty()) return items.asSequence().distinctBy{it.id.substringBefore('/')}.take(5).toList()
        val buckets=List(5){mutableListOf<Item>()}
        for(item in items) {
            val i=when {
                key in item.tags -> 0
                item.key==key || item.alias==key -> 1
                item.key.startsWith(key) || item.alias.startsWith(key) -> 2
                key in item.key -> 3
                fuzzy(key,item.key) -> 4
                else -> continue
            }
            if(buckets[i].size<5) buckets[i].add(item)
        }
        return buckets.flatten().take(5)
    }
    fun taggedFirst(query:String,matches:List<Item>):Pair<List<Item>,List<Item>> {
        val tag=fold(query)
        return matches.partition { tag in it.tags }
    }
    private fun fuzzy(key:String,name:String):Boolean {
        var i=0
        for(c in name) if(key[i]==c && ++i==key.length) return true
        if(key.length<4 || name.length<2) return false
        val total=key.length+name.length-2
        if(2*(minOf(key.length,name.length)-1)<0.62*total) return false
        val pairs=name.windowed(2).toMutableList()
        return 2*key.windowed(2).count{pairs.remove(it)} >= 0.62*total
    }
}
