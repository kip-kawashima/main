package jp.example.suido.nofusho.batch;

import java.util.List;

/**
 * 上下水道口座振替不能納付書印刷バッチ処理クラス。
 * 上下水道（上水・下水・上下水）の口座振替不能未納納付書を印刷する。
 *
 * <p>本クラスは {@link SuidoNofusho} および {@link SuidoTokusokuNofusho} と同等の
 * 実装パターンに沿って実装する。</p>
 */
public class SuidoKozaMinoNofusho {

    // eLマーク印字可否
    private static final int cElmarkPrintOk_ = 1;

    // フォーム設定インデックス定数（納付書）
    private static final int cFORMJOSUI_       = 0;
    private static final int cFORMJOSUIQREL_   = 1;
    private static final int cFORMGESUI_       = 2;
    private static final int cFORMGESUIQREL_   = 3;
    private static final int cFORMJOGESUI_     = 4;
    private static final int cFORMJOGESUIQREL_ = 5;

    // フォーム設定インデックス定数（一覧）
    private static final int cFORMLISTJOSUI_   = 0;
    private static final int cFORMLISTGESUI_   = 1;
    private static final int cFORMLISTJOGESUI_ = 2;

    /** 納付書フォーム設定リスト */
    private static final FormConfig[] FORM_CONFIG = {
        new FormConfig("ESR06061",  ConfigId.fileId_ESF06061),   // cFORMJOSUI_
        new FormConfig("ESRX86401", ConfigId.fileId_ESRX86401),  // cFORMJOSUIQREL_
        new FormConfig("ESR06063",  ConfigId.fileId_ESF06063),   // cFORMGESUI_
        new FormConfig("ESRX86402", ConfigId.fileId_ESRX86402),  // cFORMGESUIQREL_
        new FormConfig("ESR06063",  ConfigId.fileId_ESF06063),   // cFORMJOGESUI_
        new FormConfig("ESRX86403", ConfigId.fileId_ESRX86403),  // cFORMJOGESUIQREL_
    };

    /** 一覧フォーム設定リスト */
    private static final FormConfig[] FORM_CONFIG_LIST = {
        new FormConfig("ESR06069", ConfigId.fileId_ESF06069),    // cFORMLISTJOSUI_
        new FormConfig("ESR01032", ConfigId.fileId_ESF01032),    // cFORMLISTGESUI_
        new FormConfig("ESR01032", ConfigId.fileId_ESF01032),    // cFORMLISTJOGESUI_
    };

    /**
     * 主処理エントリポイント。
     *
     * <p>口座振替不能通知（twriter）は別途出力される。</p>
     *
     * @param key      印刷パラメータキー
     * @param writer   納付書帳票ライター
     * @param twriter  口座振替不能通知帳票ライター（不要な場合は null 可）
     * @param lwriter  一覧帳票ライター
     * @param fwriter  ファイルライター
     */
    public void printReport(MinoNofushoPrintKey key,
                            BatchFormWriter writer,
                            BatchFormWriter twriter,
                            BatchFormWriter lwriter,
                            BatchFormWriter fwriter) {

        // ELマーク印字設定の取得
        int elmarkprint = MakieyaSQL.getCount("GetElmarkPrint",
                new MakieyaSQL.MakieyaArgument().add("batchno", key.getBatchno()),
                int.class);

        // QRコード発行管理テーブルの登録有無を取得
        int qrcodeFlg = MakieyaSQL.getCount("GetCountQrcodeFlg",
                new MakieyaSQL.MakieyaArgument().add("batchno", key.getBatchno()),
                int.class);

        // 納付書種を R4G 系に変換
        int nofushoShu = NofushoCommonUtilsEx.convNofushoshuEx(key.getNofushoshu());

        // フォーム情報を設定
        FormConfig targetForm     = getFormConfig(nofushoShu, elmarkprint, qrcodeFlg);
        FormConfig targetTForm    = getFormConfigTsuchi(nofushoShu);
        FormConfig targetFormList = getFormConfigList(nofushoShu);
        FileConfig targetFileList = getFileConfigList(nofushoShu);

        // スプール名の設定
        String spoolRMei = targetForm.getReportId();
        String spoolTMei = targetTForm.getReportId();
        String spoolLMei = targetFormList.getReportId();
        String spoolFMei = targetFileList.getFileId();

        // 科目名称リストの取得
        String kamokuRMeiList = MakieyaSQL.selectOne("GetKamokuRMeiList",
                new MakieyaSQL.MakieyaArgument()
                        .add("kamokuList", key.getKamokuList())
                        .add("nofushoshu", nofushoShu),
                String.class);

        // 発送リスト作成
        List<NofushoDTO> hassoList = createHassoList(kamokuRMeiList, key);

        // 帳簿リスト作成
        List<ChoshuboDTO> choshuboList = createChoshuboList(key);

        // 納付書印刷
        printNofusho(key, hassoList, writer, null, lwriter, fwriter,
                targetForm, null, targetFormList, targetFileList,
                spoolRMei, "", spoolLMei, spoolFMei);

        // 口座振替不能通知出力
        String paravalue = MakieyaSQL.selectOne("GetTsuchishoParavalue",
                new MakieyaSQL.MakieyaArgument().add("batchno", key.getBatchno()),
                String.class);
        if (twriter != null && "0".equals(paravalue)) {
            List<NofushoDTO> tsuchishoList = createHassoList(kamokuRMeiList, key);
            printNofusho(key, tsuchishoList, null, twriter, null, null,
                    targetForm, targetTForm, targetFormList, targetFileList,
                    "", spoolTMei, spoolLMei, spoolFMei);
        }

        // 帳簿リスト出力
        printHMeisaiFile(key, choshuboList, lwriter, targetFormList, spoolLMei);

        // 調定毎明細出力
        printSMeisai(key, lwriter, targetFormList, spoolLMei);
    }

    /**
     * 納付書種・eLマーク・QRフラグに応じたフォーム設定を返す。
     *
     * <p>EL/QR帳票選択は {@code elmarkprint} と {@code qrcodeFlg} の両方が
     * 条件を満たす場合のみ QR 対応帳票を選択する（他クラスと同等の判定）。</p>
     *
     * @param nofushoshu  納付書種（R4G 変換済み）
     * @param elmarkprint eLマーク印字フラグ
     * @param qrcodeFlg   QRコードフラグ（1以上:あり、0:なし）
     * @return フォーム設定
     */
    FormConfig getFormConfig(int nofushoshu, int elmarkprint, int qrcodeFlg) {
        FormConfig targetForm;
        switch (EnumNofushoShuEx.cast(nofushoshu)) {
            case JOSUINOFUSHO:
                if (elmarkprint == cElmarkPrintOk_ && qrcodeFlg != 0) {
                    targetForm = FORM_CONFIG[cFORMJOSUIQREL_];
                } else {
                    targetForm = FORM_CONFIG[cFORMJOSUI_];
                }
                break;
            case GESUINOFUSHO:
                if (elmarkprint == cElmarkPrintOk_ && qrcodeFlg != 0) {
                    targetForm = FORM_CONFIG[cFORMGESUIQREL_];
                } else {
                    targetForm = FORM_CONFIG[cFORMGESUI_];
                }
                break;
            case JOGESUINOFUSHO:
                if (elmarkprint == cElmarkPrintOk_ && qrcodeFlg != 0) {
                    targetForm = FORM_CONFIG[cFORMJOGESUIQREL_];
                } else {
                    targetForm = FORM_CONFIG[cFORMJOGESUI_];
                }
                break;
            default:
                targetForm = FORM_CONFIG[cFORMJOSUI_];
                break;
        }
        return targetForm;
    }

    /**
     * 納付書種に応じた口座振替不能通知フォーム設定を返す。
     *
     * @param nofushoshu 納付書種（R4G 変換済み）
     * @return 通知フォーム設定
     */
    private FormConfig getFormConfigTsuchi(int nofushoshu) {
        switch (EnumNofushoShuEx.cast(nofushoshu)) {
            case JOSUINOFUSHO:
                return new FormConfig("ESRX86401T", ConfigId.fileId_ESRX86401T);
            case GESUINOFUSHO:
                return new FormConfig("ESRX86402T", ConfigId.fileId_ESRX86402T);
            case JOGESUINOFUSHO:
                return new FormConfig("ESRX86403T", ConfigId.fileId_ESRX86403T);
            default:
                return new FormConfig("ESRX86401T", ConfigId.fileId_ESRX86401T);
        }
    }

    /**
     * 納付書種に応じた一覧フォーム設定を返す。
     *
     * @param nofushoshu 納付書種（R4G 変換済み）
     * @return 一覧フォーム設定
     */
    FormConfig getFormConfigList(int nofushoshu) {
        FormConfig targetFormList;
        switch (EnumNofushoShuEx.cast(nofushoshu)) {
            case JOSUINOFUSHO:
                targetFormList = FORM_CONFIG_LIST[cFORMLISTJOSUI_];
                break;
            case GESUINOFUSHO:
                targetFormList = FORM_CONFIG_LIST[cFORMLISTGESUI_];
                break;
            case JOGESUINOFUSHO:
                targetFormList = FORM_CONFIG_LIST[cFORMLISTJOGESUI_];
                break;
            default:
                targetFormList = FORM_CONFIG_LIST[cFORMLISTJOSUI_];
                break;
        }
        return targetFormList;
    }

    /**
     * 納付書種に応じたファイル設定を返す。
     *
     * @param nofushoshu 納付書種（R4G 変換済み）
     * @return ファイル設定
     */
    private FileConfig getFileConfigList(int nofushoshu) {
        switch (EnumNofushoShuEx.cast(nofushoshu)) {
            case JOSUINOFUSHO:
                return new FileConfig(ConfigId.fileId_ESF06069, "ESF06069");
            case GESUINOFUSHO:
                return new FileConfig(ConfigId.fileId_ESF01032, "ESF01032");
            case JOGESUINOFUSHO:
                return new FileConfig(ConfigId.fileId_ESF01032, "ESF01032");
            default:
                return new FileConfig(ConfigId.fileId_ESF06069, "ESF06069");
        }
    }

    /**
     * 口座振替不能未納用の発送リストを作成する。
     *
     * @param kamokuRMeiList 科目略名リスト（CSV）
     * @param key            印刷パラメータキー
     * @return 発送リスト
     */
    private List<NofushoDTO> createHassoList(String kamokuRMeiList,
                                             MinoNofushoPrintKey key) {
        MakieyaSQL.MakieyaArgument arg = new MakieyaSQL.MakieyaArgument()
                .add("batchno",       key.getBatchno())
                .add("nofushoshu",    key.getNofushoshu())
                .add("order",         key.getOrder())
                .add("choteiNendo",   key.getChoteiNendo())
                .add("kamokuList",    key.getKamokuList())
                .add("kamokuRMeiList", kamokuRMeiList);
        return MakieyaSQL.selectList("GetSuidoKozaMinoNofushoHassoList", arg, NofushoDTO.class);
    }

    /**
     * 帳簿用リストを作成する。
     *
     * <p>科目別・調定年度別の集計情報を取得する。</p>
     *
     * @param key 印刷パラメータキー
     * @return 帳簿リスト
     */
    private List<ChoshuboDTO> createChoshuboList(MinoNofushoPrintKey key) {
        MakieyaSQL.MakieyaArgument arg = new MakieyaSQL.MakieyaArgument()
                .add("batchno",     key.getBatchno())
                .add("nofushoshu",  key.getNofushoshu())
                .add("choteiNendo", key.getChoteiNendo())
                .add("kamokuList",  key.getKamokuList());
        return MakieyaSQL.selectList("GetSuidoKozaMinoChoshuboList", arg, ChoshuboDTO.class);
    }

    /**
     * 納付書および口座振替不能通知を印刷する。
     *
     * @param key            印刷パラメータキー
     * @param dataList       印刷データリスト
     * @param writer         納付書帳票ライター（不要な場合は null 可）
     * @param twriter        口座振替不能通知ライター（不要な場合は null 可）
     * @param lwriter        一覧帳票ライター（不要な場合は null 可）
     * @param fwriter        ファイルライター（不要な場合は null 可）
     * @param targetForm     納付書フォーム設定
     * @param targetTForm    通知フォーム設定（不要な場合は null 可）
     * @param targetFormList 一覧フォーム設定
     * @param targetFileList ファイル設定
     * @param spoolRMei      スプール名（納付書）
     * @param spoolTMei      スプール名（通知）
     * @param spoolLMei      スプール名（一覧）
     * @param spoolFMei      スプール名（ファイル）
     */
    private void printNofusho(MinoNofushoPrintKey key,
                              List<NofushoDTO> dataList,
                              BatchFormWriter writer,
                              BatchFormWriter twriter,
                              BatchFormWriter lwriter,
                              BatchFormWriter fwriter,
                              FormConfig targetForm,
                              FormConfig targetTForm,
                              FormConfig targetFormList,
                              FileConfig targetFileList,
                              String spoolRMei,
                              String spoolTMei,
                              String spoolLMei,
                              String spoolFMei) {

        BatchFormWriter activeWriter = writer != null ? writer : twriter;
        FormConfig activeForm = writer != null ? targetForm
                : (targetTForm != null ? targetTForm : targetForm);

        int count     = 0;
        int printPage = 1;
        String skbtid = "";

        for (NofushoDTO dto : dataList) {
            count++;

            // 帳票整理番号の取得
            String chohyoSeiriNo = ChohyoSeiriNoManager.getInstance()
                    .insert(activeForm.getReportId(), dto.getPersonno());

            // 標準納付書DTOの編集
            StdNofushoFormDTOEx nofu = BatchNofushoUtils.editStdNofusho(
                    dto, EnumNofuShoriKbn.NOMAL.getValue(),
                    activeForm.getReportId(),
                    writer != null ? spoolRMei : spoolTMei,
                    printPage, count, skbtid, chohyoSeiriNo);

            // eLマーク印字（1枚2頁印字のため Map 印字）
            if (count % 2 == 0) {
                activeWriter.printField("ImgeLMark1", nofu.getImgelmark());
            } else {
                activeWriter.printField("ImgeLMark", nofu.getImgelmark());
                activeWriter.printField("ImgeLMark1", null);
            }

            // 水道納付書対応
            if (key.getNofushoshu() >= EnumNofushoShuEx.JOSUINOFUSHO.getValue()
                    && key.getNofushoshu() <= EnumNofushoShuEx.JOGESUICVSNOFUSHO.getValue()) {

                BatchNofushoUtilsEx batchUtilEx = new BatchNofushoUtilsEx();
                SuidoCvsNofushoFormDTO suidonofu = batchUtilEx.getSuidoNofusho(dto);

                // 市町村コードと帳票IDに応じた公印/認証文の制御
                // ※ 文字列比較は equals を使用する（== は参照比較のため不可）
                if (dto.getSichosoncd() == 343
                        && activeForm.getReportId().equals("ESRX86403")) {
                    activeWriter.printField("KoinFlg", "1");
                }

                activeWriter.print(suidonofu);
            }

            // 納付書の出力
            activeWriter.printLine(nofu);

            printPage++;
        }
    }

    /**
     * 帳簿（チェックシート）ファイルを出力する。
     *
     * <p>科目別・調定年度別の集計行を一覧帳票に出力する。</p>
     *
     * @param key            印刷パラメータキー
     * @param choshuboList   帳簿リスト
     * @param lwriter        一覧帳票ライター
     * @param targetFormList 一覧フォーム設定
     * @param spoolLMei      スプール名（一覧）
     */
    private void printHMeisaiFile(MinoNofushoPrintKey key,
                                  List<ChoshuboDTO> choshuboList,
                                  BatchFormWriter lwriter,
                                  FormConfig targetFormList,
                                  String spoolLMei) {
        if (lwriter == null || choshuboList == null || choshuboList.isEmpty()) {
            return;
        }

        for (ChoshuboDTO choshubo : choshuboList) {
            ChoshuboFormDTO choshuboDto = BatchNofushoUtils.editChoshubo(
                    choshubo, targetFormList.getReportId(), spoolLMei);
            lwriter.printLine(choshuboDto);
        }
    }

    /**
     * 調定毎明細を出力する（帳票ライターへの出力）。
     *
     * <p>調定毎に集計された明細情報を一覧帳票に出力する。
     * {@link SuidoNofusho} / {@link SuidoTokusokuNofusho} の printSofuList 相当。</p>
     *
     * @param key            印刷パラメータキー
     * @param lwriter        一覧帳票ライター
     * @param targetFormList 一覧フォーム設定
     * @param spoolLMei      スプール名（一覧）
     */
    private void printSMeisai(MinoNofushoPrintKey key,
                              BatchFormWriter lwriter,
                              FormConfig targetFormList,
                              String spoolLMei) {
        if (lwriter == null) {
            return;
        }

        List<SMeisaiDTO> meisaiList = createSMeisaiList(key);
        for (SMeisaiDTO meisai : meisaiList) {
            SMeisaiFormDTO meisaiDto = BatchNofushoUtils.editSMeisai(
                    meisai, targetFormList.getReportId(), spoolLMei);
            lwriter.printLine(meisaiDto);
        }
    }

    /**
     * 調定毎明細をファイルに出力する。
     *
     * <p>調定毎に集計された明細情報をファイル出力する。
     * {@link #printSMeisai} のファイル出力版。</p>
     *
     * @param key            印刷パラメータキー
     * @param fwriter        ファイルライター
     * @param targetFileList ファイル設定
     * @param spoolFMei      スプール名（ファイル）
     */
    private void printSMeisaiFile(MinoNofushoPrintKey key,
                                  BatchFormWriter fwriter,
                                  FileConfig targetFileList,
                                  String spoolFMei) {
        if (fwriter == null) {
            return;
        }

        List<SMeisaiDTO> meisaiList = createSMeisaiList(key);
        for (SMeisaiDTO meisai : meisaiList) {
            SMeisaiFormDTO meisaiDto = BatchNofushoUtils.editSMeisai(
                    meisai, targetFileList.getFileId(), spoolFMei);
            fwriter.printLine(meisaiDto);
        }
    }

    /**
     * 調定毎明細リストを作成する。
     *
     * @param key 印刷パラメータキー
     * @return 調定毎明細リスト
     */
    private List<SMeisaiDTO> createSMeisaiList(MinoNofushoPrintKey key) {
        MakieyaSQL.MakieyaArgument arg = new MakieyaSQL.MakieyaArgument()
                .add("batchno",     key.getBatchno())
                .add("nofushoshu",  key.getNofushoshu())
                .add("choteiNendo", key.getChoteiNendo())
                .add("kamokuList",  key.getKamokuList());
        return MakieyaSQL.selectList("GetSuidoKozaMinoSMeisaiList", arg, SMeisaiDTO.class);
    }
}
