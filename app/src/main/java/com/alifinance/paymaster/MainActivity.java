package com.alifinance.paymaster;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.text.NumberFormat;
import java.util.Locale;

public class MainActivity extends Activity {
    private FinanceDb db;
    private LinearLayout page;
    private TextView summary;
    private static final int CREATE_BACKUP = 41;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        db = new FinanceDb(this);
        showHome();
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }
    private TextView text(String s, int size, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size);
        t.setTextColor(0xff18212f); t.setPadding(dp(8),dp(8),dp(8),dp(8));
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }
    private Button button(String s, Runnable r) {
        Button b = new Button(this); b.setText(s); b.setOnClickListener(v -> r.run()); return b;
    }
    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(12),dp(8),dp(12),dp(12)); return l;
    }
    private void base(String title) {
        ScrollView scroll = new ScrollView(this);
        page = column();
        scroll.addView(page);
        setContentView(scroll);
        page.addView(text("Paymaster Independent",22,true));
        page.addView(text(title,18,true));
        LinearLayout nav = new LinearLayout(this);
        String[] tabs={"Home","Accounts","Transactions","Budgets","Goals","Projects","Backup"};
        for(String tab:tabs) {
            Button b=new Button(this); b.setText(tab); b.setTextSize(10);
            b.setOnClickListener(v -> navigate(tab));
            nav.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));
        }
        page.addView(nav);
        page.addView(new View(this),new LinearLayout.LayoutParams(1,dp(8)));
    }
    private void navigate(String tab) {
        switch(tab) {
            case "Accounts": showAccounts(); break;
            case "Transactions": showTransactions(); break;
            case "Budgets": showBudgets(); break;
            case "Goals": showGoals(); break;
            case "Projects": showProjects(); break;
            case "Backup": showBackup(); break;
            default: showHome();
        }
    }
    private void showHome() {
        base("Dashboard");
        double income=db.sum("income"), expense=db.sum("expense");
        page.addView(text("Balance overview",16,true));
        page.addView(text("Income: "+money(income),16,false));
        page.addView(text("Expenses: "+money(expense),16,false));
        page.addView(text("Net: "+money(income-expense),20,true));
        page.addView(text("Accounts: "+db.count("accounts")+"   Transactions: "+db.count("transactions"),14,false));
        page.addView(text("Budgets: "+db.count("budgets")+"   Goals: "+db.count("goals")+"   Projects: "+db.count("projects"),14,false));
        page.addView(text("Your data is stored locally on this device.",13,false));
    }
    private String money(double v) { return NumberFormat.getCurrencyInstance(Locale.getDefault()).format(v); }
    private void showAccounts() {
        base("Accounts");
        page.addView(button("+ Add account",()->form("New account",new String[]{"Name","Opening balance"}, vals->{
            db.exec("INSERT INTO accounts(name,balance) VALUES(?,?)",vals[0],number(vals[1])); showAccounts();
        })));
        list("SELECT id,name,balance FROM accounts ORDER BY id DESC", c -> "#"+c.getLong(0)+"  "+c.getString(1)+" — "+money(c.getDouble(2)));
    }
    private void showTransactions() {
        base("Transactions");
        page.addView(button("+ Add transaction",()->{
            final EditText amount=new EditText(this); amount.setHint("Amount"); amount.setInputType(8194);
            final EditText note=new EditText(this); note.setHint("Description");
            final Spinner type=new Spinner(this); type.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"expense","income"}));
            final EditText account=new EditText(this); account.setHint("Account ID (optional)"); account.setInputType(2);
            LinearLayout box=column(); box.addView(type); box.addView(amount); box.addView(note); box.addView(account);
            new AlertDialog.Builder(this).setTitle("New transaction").setView(box)
                .setPositiveButton("Save",(d,w)->{ db.exec("INSERT INTO transactions(type,amount,note,account_id,created_at) VALUES(?,?,?,?,strftime('%s','now'))",type.getSelectedItem().toString(),number(amount.getText().toString()),note.getText().toString(),nullableLong(account.getText().toString())); showTransactions();})
                .setNegativeButton("Cancel",null).show();
        }));
        list("SELECT id,type,amount,note FROM transactions ORDER BY id DESC LIMIT 100", c -> "#"+c.getLong(0)+"  "+c.getString(1).toUpperCase()+"  "+money(c.getDouble(2))+"  "+c.getString(3));
    }
    private void showBudgets() {
        base("Budgets");
        page.addView(button("+ Add budget",()->form("New budget",new String[]{"Category","Limit amount"},v->{db.exec("INSERT INTO budgets(category,amount) VALUES(?,?)",v[0],number(v[1]));showBudgets();})));
        list("SELECT id,category,amount FROM budgets ORDER BY id DESC",c->c.getString(1)+" — "+money(c.getDouble(2)));
    }
    private void showGoals() {
        base("Goals");
        page.addView(button("+ Add goal",()->form("New goal",new String[]{"Name","Target amount"},v->{db.exec("INSERT INTO goals(name,target,saved) VALUES(?,?,0)",v[0],number(v[1]));showGoals();})));
        list("SELECT id,name,target,saved FROM goals ORDER BY id DESC",c->c.getString(1)+" — "+money(c.getDouble(3))+" / "+money(c.getDouble(2)));
    }
    private void showProjects() {
        base("Projects");
        page.addView(button("+ Add project",()->form("New project",new String[]{"Project name","Description"},v->{db.exec("INSERT INTO projects(name,description) VALUES(?,?)",v[0],v[1]);showProjects();})));
        list("SELECT id,name,description FROM projects ORDER BY id DESC",c->c.getString(1)+" — "+c.getString(2));
    }
    private void showBackup() {
        base("Backup & Restore");
        page.addView(text("Create a database backup file. Restore/import will be added after the schema migration format is finalized.",14,false));
        page.addView(button("Export backup",()->{
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT); i.setType("application/x-sqlite3");
            i.putExtra(Intent.EXTRA_TITLE,"paymaster-independent.db"); startActivityForResult(i,CREATE_BACKUP);
        }));
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==CREATE_BACKUP && resultCode==RESULT_OK && data!=null) {
            try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData());
                java.io.InputStream in=new java.io.FileInputStream(getDatabasePath("finance.db"))) {
                byte[] buf=new byte[8192]; int n; while((n=in.read(buf))>0) out.write(buf,0,n);
                Toast.makeText(this,"Backup exported",Toast.LENGTH_LONG).show();
            } catch(Exception e) { Toast.makeText(this,"Backup failed: "+e.getMessage(),Toast.LENGTH_LONG).show(); }
        }
    }
    interface Values { void save(String[] values); }
    private void form(String title,String[] hints,Values callback) {
        LinearLayout box=column(); EditText[] inputs=new EditText[hints.length];
        for(int i=0;i<hints.length;i++){inputs[i]=new EditText(this);inputs[i].setHint(hints[i]);box.addView(inputs[i]);}
        new AlertDialog.Builder(this).setTitle(title).setView(box).setPositiveButton("Save",(d,w)->{
            String[] v=new String[inputs.length]; for(int i=0;i<v.length;i++)v[i]=inputs[i].getText().toString().trim();
            callback.save(v);
        }).setNegativeButton("Cancel",null).show();
    }
    interface Row { String render(Cursor c); }
    private void list(String sql,Row row) {
        try(Cursor c=db.raw(sql)) {
            if(!c.moveToFirst()){page.addView(text("No records yet.",14,false));return;}
            do { page.addView(text(row.render(c),14,false)); View line=new View(this);line.setBackgroundColor(0xffdddddd);page.addView(line,new LinearLayout.LayoutParams(-1,dp(1))); } while(c.moveToNext());
        }
    }
    private double number(String s){try{return Double.parseDouble(s);}catch(Exception e){return 0;}}
    private Object nullableLong(String s){try{return Long.parseLong(s);}catch(Exception e){return null;}}

    static class FinanceDb extends SQLiteOpenHelper {
        FinanceDb(Context c){super(c,"finance.db",null,1);}
        public void onCreate(SQLiteDatabase d){
            d.execSQL("CREATE TABLE accounts(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,balance REAL NOT NULL DEFAULT 0)");
            d.execSQL("CREATE TABLE transactions(id INTEGER PRIMARY KEY AUTOINCREMENT,type TEXT NOT NULL,amount REAL NOT NULL,note TEXT,account_id INTEGER,created_at INTEGER NOT NULL)");
            d.execSQL("CREATE TABLE budgets(id INTEGER PRIMARY KEY AUTOINCREMENT,category TEXT NOT NULL,amount REAL NOT NULL)");
            d.execSQL("CREATE TABLE goals(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,target REAL NOT NULL,saved REAL NOT NULL DEFAULT 0)");
            d.execSQL("CREATE TABLE projects(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,description TEXT)");
        }
        public void onUpgrade(SQLiteDatabase d,int oldV,int newV){}
        void exec(String sql,Object...args){getWritableDatabase().execSQL(sql,args);}
        Cursor raw(String sql){return getReadableDatabase().rawQuery(sql,null);}
        long count(String table){try(Cursor c=raw("SELECT COUNT(*) FROM "+table)){return c.moveToFirst()?c.getLong(0):0;}}
        double sum(String type){try(Cursor c=getReadableDatabase().rawQuery("SELECT COALESCE(SUM(amount),0) FROM transactions WHERE type=?",new String[]{type})){return c.moveToFirst()?c.getDouble(0):0;}}
    }
}
